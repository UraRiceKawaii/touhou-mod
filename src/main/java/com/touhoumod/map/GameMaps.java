package com.touhoumod.map;

import com.touhoumod.respawn.SpawnPoints;
import com.touhoumod.util.SafeSpots;
import com.touhoumod.zone.CaptureZone;
import com.touhoumod.zone.Zones;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;

/**
 * 지을 수 있는 맵 목록과 지어 둔 맵 관리 (/touhou map, 맵 설치 아이템).
 *
 * <p>월드에는 맵이 한 번에 하나만 있다. 새 맵을 지으면 전에 지은 맵의 블록을 원래대로 되돌린 뒤 짓는다
 * ({@link PlacedMapData}에 원래 블록과 위치를 저장). 원래 블록을 저장하기 전에 지은 예전 크기의 1번 맵은
 * {@link LegacyMapOne}이 찾아서 지운다. 점령지와 부활 포인트도 모두 지우고 새 맵의 것으로 설치한다.
 * 새 맵은 클래스 하나를 만들고 {@link #MAPS}에 한 줄 추가한다.
 */
public final class GameMaps {
	/** 맵 번호 → 짓는 방법 (builder, 1층 바닥 블록 높이). */
	private static final Map<Integer, BiConsumer<MapBuilder, Integer>> MAPS = Map.of(
			1, MapOne::build);

	private GameMaps() {
	}

	public static List<Integer> ids() {
		return MAPS.keySet().stream().sorted().toList();
	}

	private static PlacedMapData data(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(PlacedMapData.TYPE);
	}

	/** 지어 둔 맵의 번호와 자리 (맵 좌표 (0, 0)의 월드 x, z, 1층 바닥 높이). */
	public record Placement(int mapId, ResourceKey<Level> dimension, int originX, int floorY, int originZ) {
	}

	/**
	 * 지금 지어 둔 맵. 저장된 기록이 있으면 그 자리, 기록에 자리가 없거나 기록 없이 지은 예전 1번 맵이면
	 * 남아 있는 점령지로 자리를 찾는다. 못 찾으면 빈 값.
	 */
	public static Optional<Placement> current(MinecraftServer server) {
		PlacedMapData.PlacedMap placed = data(server).placed;
		if (placed != null && placed.knowsOrigin()) {
			return Optional.of(new Placement(placed.mapId(), placed.dimension(), placed.originX(), placed.floorY(),
					placed.originZ()));
		}
		int mapId = placed != null ? placed.mapId() : 1;
		return LegacyMapOne.find(server).map(site ->
				new Placement(mapId, site.dimension(), site.originX(), site.floorY(), site.originZ()));
	}

	/**
	 * 지은 결과.
	 *
	 * @param removedMap 새로 짓기 전에 지운 맵 번호 (없었으면 null)
	 * @param arrival    맵을 지은 플레이어가 옮겨질 곳 (없으면 null)
	 */
	public record Result(boolean found, int changedBlocks, List<String> problems, Integer removedMap, Vec3 arrival) {
	}

	/**
	 * 맵을 짓는다. 맵 좌표 (0, 0)이 월드 (originX, originZ)에 오고, 높이는 floorY(1층 바닥 블록)를 기준으로 한다.
	 * 점령지와 부활 포인트를 모두 지우고, 전에 지은 맵(예전 크기 맵 포함)을 원래 블록으로 되돌린 뒤 짓는다.
	 * 다 지은 뒤 블록에 끼인 플레이어는 바로 위 안전한 곳으로 옮긴다.
	 */
	public static Result build(ServerLevel level, int id, int originX, int floorY, int originZ) {
		BiConsumer<MapBuilder, Integer> map = MAPS.get(id);
		if (map == null) {
			return new Result(false, 0, List.of(), null, null);
		}
		MinecraftServer server = level.getServer();
		Integer removed = clearPlaced(server).orElse(null);

		MapBuilder builder = new MapBuilder(level, originX, originZ);
		map.accept(builder, floorY);
		PlacedMapData data = data(server);
		data.placed = PlacedMapData.PlacedMap.of(id, level.dimension(), originX, floorY, originZ,
				builder.originals());
		data.setDirty();

		AABB area = builder.changedArea();
		if (area != null) {
			SafeSpots.unstickPlayers(level, area);
		}
		return new Result(true, builder.changed(), List.copyOf(builder.problems()), removed, builder.arrival());
	}

	/**
	 * 지어 둔 맵을 지운다: 점령지, 부활 포인트를 지우고 맵 블록을 원래대로 되돌린다.
	 *
	 * @return 지운 맵 번호, 지어 둔 맵이 없었으면 빈 값
	 */
	public static Optional<Integer> remove(MinecraftServer server) {
		if (current(server).isEmpty() && data(server).placed == null) {
			return Optional.empty();
		}
		return clearPlaced(server);
	}

	/**
	 * 점령지, 부활 포인트를 지우고 지어 둔 맵을 되돌린다. 기록이 없으면 예전 크기 1번 맵을 찾아 지운다.
	 * 순서: 점령지, 부활 포인트(맵 위에 지은 것)를 먼저 되돌린 뒤 맵 블록을 되돌린다.
	 */
	private static Optional<Integer> clearPlaced(MinecraftServer server) {
		// 점령지를 지우기 전에 찾아야 한다 (예전 맵은 점령지 위치로 찾음).
		Optional<LegacyMapOne.Site> legacy = data(server).placed == null ? LegacyMapOne.find(server) : Optional.empty();
		clearGameObjects(server);
		Optional<Integer> removed = restorePlaced(server);
		if (legacy.isPresent()) {
			LegacyMapOne.clear(server, legacy.get());
			return Optional.of(1);
		}
		return removed;
	}

	/** 모든 점령지와 부활 포인트를 지운다 (각자 원래 블록으로 되돌림). */
	private static void clearGameObjects(MinecraftServer server) {
		for (CaptureZone zone : Zones.all(server)) {
			ServerLevel zoneLevel = server.getLevel(zone.dimension());
			if (zoneLevel != null) {
				Zones.remove(zoneLevel, zone);
			}
		}
		SpawnPoints.clear(server);
	}

	/** 지어 둔 맵의 블록을 원래대로 되돌리고 기록을 지운다. 되돌린 곳에 끼인 플레이어는 위로 옮긴다. */
	private static Optional<Integer> restorePlaced(MinecraftServer server) {
		PlacedMapData data = data(server);
		PlacedMapData.PlacedMap placed = data.placed;
		if (placed == null) {
			return Optional.empty();
		}
		data.placed = null;
		data.setDirty();
		ServerLevel level = server.getLevel(placed.dimension());
		if (level == null) {
			return Optional.of(placed.mapId());
		}
		int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
		for (int i = 0; i < placed.size(); i++) {
			BlockPos pos = placed.pos(i);
			if (level.getBlockState(pos) != placed.state(i)) {
				level.setBlock(pos, placed.state(i), Block.UPDATE_CLIENTS);
			}
			minX = Math.min(minX, pos.getX());
			minY = Math.min(minY, pos.getY());
			minZ = Math.min(minZ, pos.getZ());
			maxX = Math.max(maxX, pos.getX());
			maxY = Math.max(maxY, pos.getY());
			maxZ = Math.max(maxZ, pos.getZ());
		}
		if (placed.size() > 0) {
			SafeSpots.unstickPlayers(level, new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1));
		}
		return Optional.of(placed.mapId());
	}
}

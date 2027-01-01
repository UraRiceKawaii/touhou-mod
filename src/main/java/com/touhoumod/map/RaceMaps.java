package com.touhoumod.map;

import com.touhoumod.race.Race;
import com.touhoumod.util.SafeSpots;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/**
 * 지어 둔 레이싱 맵 관리 (/touhou race map). 대전 맵({@link GameMaps})과 따로 저장되어 함께 있을 수 있고, 서로 겹치면 짓지 않는다.
 * 월드에 하나만 있고, 원래 블록을 저장해 두었다가 지우거나 다시 지을 때 되돌린다.
 */
public final class RaceMaps {
	/** {@link PlacedMapData}에 적는 번호 (레이싱 맵은 하나뿐이라 뜻은 없다). */
	private static final int MAP_ID = 0;

	/** 지어 둔 자리: 트랙 좌표 (0, 0)의 월드 x, z와 가장 낮은 길바닥의 윗면 높이 y. */
	public record Site(ResourceKey<Level> dimension, int x, int y, int z) {
		public ServerLevel level(MinecraftServer server) {
			return server.getLevel(dimension);
		}
	}

	/** 지은 결과. problem이 있으면 짓지 않았다. */
	public record Result(Component problem, ServerLevel level, Vec3 arrival, int changedBlocks) {
		private static Result fail(String key) {
			return new Result(Component.translatable(key), null, null, 0);
		}
	}

	private RaceMaps() {
	}

	private static PlacedMapData data(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(PlacedMapData.RACE_TYPE);
	}

	/** 지어 둔 레이싱 맵의 자리. 없으면 빈 값. */
	public static Optional<Site> site(MinecraftServer server) {
		PlacedMapData.PlacedMap placed = data(server).placed;
		return placed == null || server.getLevel(placed.dimension()) == null ? Optional.empty()
				: Optional.of(new Site(placed.dimension(), placed.originX(), placed.floorY() + 1, placed.originZ()));
	}

	/** player가 선 곳이 출발선 가운데가 되게 짓는다. 전에 지은 레이싱 맵은 원래 블록으로 되돌린다. */
	public static Result create(ServerPlayer player) {
		return create(player.level(), new BlockPos(player.getBlockX(), player.getOnPos().getY(), player.getBlockZ()));
	}

	/** 바닥 블록 start가 출발선 가운데 길바닥이 되게 짓는다 (맵 설치 아이템). */
	public static Result create(ServerLevel level, BlockPos start) {
		return build(level, start.getX() - RaceMap.START_X, start.getY(), start.getZ() - RaceMap.START_Z);
	}

	/** 지어 둔 자리에 다시 짓는다. */
	public static Result reset(MinecraftServer server) {
		Site site = site(server).orElse(null);
		return site == null ? Result.fail("message.touhoumod.race.no_map")
				: build(site.level(server), site.x(), site.y() - 1, site.z());
	}

	private static Result build(ServerLevel level, int originX, int floorY, int originZ) {
		if (Race.isRunning()) {
			return Result.fail("message.touhoumod.race.map_running");
		}
		if (floorY - 1 < level.getMinY() || floorY + RaceMap.TOP > level.getMaxY()) {
			return Result.fail("message.touhoumod.race.map_height");
		}
		MinecraftServer server = level.getServer();
		AABB area = area(originX, floorY, originZ);
		if (GameMaps.builtArea(server).filter(b -> b.dimension() == level.dimension() && b.area().intersects(area))
				.isPresent()) {
			return Result.fail("message.touhoumod.race.map_overlap");
		}
		clear(server);
		MapBuilder builder = new MapBuilder(level, originX, originZ);
		RaceMap.build(builder, floorY);
		PlacedMapData data = data(server);
		data.placed = PlacedMapData.PlacedMap.of(MAP_ID, level.dimension(), originX, floorY, originZ,
				builder.originals());
		data.setDirty();
		MapBuilder.clearFreshDrops(level, area);
		SafeSpots.unstickPlayers(level, area);
		return new Result(null, level, builder.arrival(), builder.changed());
	}

	/** 지어 둔 레이싱 맵을 지우고 원래 지형으로 되돌린다. 못 하면 그 이유, 했으면 null. */
	public static Component remove(MinecraftServer server) {
		if (Race.isRunning()) {
			return Component.translatable("message.touhoumod.race.map_running");
		}
		return clear(server) ? null : Component.translatable("message.touhoumod.race.no_map");
	}

	private static boolean clear(MinecraftServer server) {
		PlacedMapData data = data(server);
		PlacedMapData.PlacedMap placed = data.placed;
		if (placed == null) {
			return false;
		}
		data.placed = null;
		data.setDirty();
		GameMaps.restoreBlocks(server, placed);
		return true;
	}

	/** area가 지어 둔 레이싱 맵과 겹치는지 (대전 맵을 지을 때). */
	static boolean overlaps(ServerLevel level, AABB area) {
		return site(level.getServer()).filter(s -> s.dimension() == level.dimension()
				&& area(s.x(), s.y() - 1, s.z()).intersects(area)).isPresent();
	}

	private static AABB area(int originX, int floorY, int originZ) {
		return new AABB(originX + RaceMap.MIN_X, floorY - 1, originZ + RaceMap.MIN_Z, originX + RaceMap.MAX_X + 1,
				floorY + RaceMap.TOP + 1, originZ + RaceMap.MAX_Z + 1);
	}
}

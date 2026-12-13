package com.touhoumod.respawn;

import com.touhoumod.team.ZoneTeam;
import com.touhoumod.zone.Zones;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 팀 부활 포인트 관리. 팀마다 하나만 있고, 새로 설치하면 그 팀의 기존 포인트를 바꾼다.
 * 포인트 발밑에 팀 색 콘크리트 바닥({@link #size}×{@link #size}, 부활 지역과 같은 위치, 크기)을 깔고,
 * 삭제하거나 옮기면 원래 블록으로 되돌린다. 점령지 블록과 겹치는 칸은 건드리지 않는다.
 * 부활 지역 규칙(상대 팀 출입 금지, 데미지 무시)은 {@link SpawnZones}.
 */
public final class SpawnPoints {
	private SpawnPoints() {
	}

	private static SpawnPointData data(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(SpawnPointData.TYPE);
	}

	/** 부활 지역(= 바닥 표시) 정사각형 한 변의 블록 수 (홀수). */
	public static int size(MinecraftServer server) {
		return data(server).size;
	}

	/**
	 * 부활 지역 크기를 바꾸고, 모든 부활 포인트의 바닥을 새 크기로 다시 깐다.
	 * 홀수가 아니거나 범위를 벗어나면 false.
	 */
	public static boolean setSize(MinecraftServer server, int size) {
		if (!RespawnConfig.isValidZoneSize(size)) {
			return false;
		}
		SpawnPointData data = data(server);
		data.points.values().forEach(point -> restoreFloor(server, point));
		data.size = size;
		data.points.replaceAll((team, point) -> placeFloor(server, team, point));
		data.setDirty();
		return true;
	}

	public static Optional<SpawnPoint> get(MinecraftServer server, ZoneTeam team) {
		return Optional.ofNullable(data(server).points.get(team));
	}

	public static Map<ZoneTeam, SpawnPoint> all(MinecraftServer server) {
		return Map.copyOf(data(server).points);
	}

	/**
	 * 바닥이 지금 크기와 다르게 깔려 있는 포인트가 있으면 (기본 크기가 바뀌기 전에 깐 월드) 모든 바닥을 지금 크기로
	 * 다시 깐다. 서버가 켜질 때 부른다.
	 */
	static void refitFloors(MinecraftServer server) {
		SpawnPointData data = data(server);
		int half = data.size / 2;
		boolean outdated = data.points.values().stream().anyMatch(point -> {
			if (point.floor().isEmpty()) {
				return false;
			}
			int reach = point.floor().stream().mapToInt(block -> Math.max(
					Math.abs(block.pos().getX() - point.floorCenter().getX()),
					Math.abs(block.pos().getZ() - point.floorCenter().getZ()))).max().orElse(half);
			return reach != half;
		});
		if (outdated) {
			setSize(server, data.size);
		}
	}

	/** 설치 (그 팀의 기존 포인트는 바닥을 되돌리고 바뀐다). */
	public static void set(MinecraftServer server, ZoneTeam team, SpawnPoint point) {
		SpawnPointData data = data(server);
		SpawnPoint old = data.points.remove(team);
		if (old != null) {
			restoreFloor(server, old);
		}
		data.points.put(team, placeFloor(server, team, point));
		data.setDirty();
	}

	/** @return 삭제했으면 true (원래 없었으면 false) */
	public static boolean remove(MinecraftServer server, ZoneTeam team) {
		SpawnPointData data = data(server);
		SpawnPoint old = data.points.remove(team);
		if (old == null) {
			return false;
		}
		restoreFloor(server, old);
		data.setDirty();
		return true;
	}

	/** @return 삭제한 개수 */
	public static int clear(MinecraftServer server) {
		SpawnPointData data = data(server);
		int count = data.points.size();
		data.points.values().forEach(point -> restoreFloor(server, point));
		data.points.clear();
		data.setDirty();
		return count;
	}

	/** 발밑에 팀 색 바닥을 깔고, 원래 블록을 기억한 포인트를 돌려준다. */
	private static SpawnPoint placeFloor(MinecraftServer server, ZoneTeam team, SpawnPoint point) {
		ServerLevel level = server.getLevel(point.dimension());
		if (level == null) {
			return point;
		}
		BlockState floorBlock = team.concrete();
		BlockPos center = point.floorCenter();
		int half = size(server) / 2;
		List<SpawnPoint.FloorBlock> originals = new ArrayList<>();
		for (int dx = -half; dx <= half; dx++) {
			for (int dz = -half; dz <= half; dz++) {
				BlockPos pos = center.offset(dx, 0, dz);
				if (!level.isInWorldBounds(pos) || Zones.isZoneBlock(level, pos)) {
					continue;
				}
				originals.add(new SpawnPoint.FloorBlock(pos, level.getBlockState(pos)));
				level.setBlock(pos, floorBlock, Block.UPDATE_ALL);
			}
		}
		return new SpawnPoint(point.dimension(), point.pos(), point.yaw(), List.copyOf(originals));
	}

	private static void restoreFloor(MinecraftServer server, SpawnPoint point) {
		ServerLevel level = server.getLevel(point.dimension());
		if (level == null) {
			return;
		}
		for (SpawnPoint.FloorBlock original : point.floor()) {
			level.setBlock(original.pos(), original.state(), Block.UPDATE_ALL);
		}
	}
}

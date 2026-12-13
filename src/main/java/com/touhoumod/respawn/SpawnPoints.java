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
 * 포인트 발밑에 팀 색 콘크리트 바닥({@link RespawnConfig#FLOOR_SIZE}×{@link RespawnConfig#FLOOR_SIZE})을 깔고,
 * 삭제하거나 옮기면 원래 블록으로 되돌린다. 점령지 블록과 겹치는 칸은 건드리지 않는다.
 */
public final class SpawnPoints {
	private SpawnPoints() {
	}

	private static SpawnPointData data(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(SpawnPointData.TYPE);
	}

	public static Optional<SpawnPoint> get(MinecraftServer server, ZoneTeam team) {
		return Optional.ofNullable(data(server).points.get(team));
	}

	public static Map<ZoneTeam, SpawnPoint> all(MinecraftServer server) {
		return Map.copyOf(data(server).points);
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
		int half = RespawnConfig.FLOOR_SIZE / 2;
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

package com.touhoumod.respawn;

import com.touhoumod.team.ZoneTeam;
import com.touhoumod.util.SafeSpots;
import com.touhoumod.zone.Zones;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 팀 부활 포인트 관리. 팀마다 하나만 있고, 새로 설치하면 그 팀의 기존 포인트를 바꾼다.
 *
 * <p>부활 구역(발코니, {@link SpawnPoint#balcony()}): 포인트 발밑을 중심으로 {@link RespawnConfig#ZONE_SIZE}×
 * {@link RespawnConfig#ZONE_SIZE} 바닥(팀 색 콘크리트 = 부활 지역 바닥 표시)을 깐 높이 6의 단상. 벽은 없고, 바닥 위는
 * {@link RespawnConfig#BALCONY_CLEAR_HEIGHT}칸까지 비운다. 바닥 아래는 기준 블록(1층 바닥) 바로 위까지 꽉 채운다
 * ({@link RespawnConfig#BALCONY_FILL_BLOCK}). 네 옆면이 모두 수직 벽이라 1층에서 올라올 발판이 없다.
 * 짓거나 되돌린 뒤에는 블록에 끼인 플레이어를 바로 위 안전한 곳으로 옮긴다 ({@link SafeSpots}).
 * 바닥만 깐 예전 포인트는 바닥만 다시 깐다.
 *
 * <p>설치 범위의 원래 블록은 포인트에 저장해 두고, 삭제하거나 새로 설치해서 바뀌면 되돌린다.
 * 점령지 블록과 겹치는 칸은 건드리지 않는다. 부활 지역 규칙(상대 팀 출입 금지, 데미지 무시)은 {@link SpawnZones}.
 */
public final class SpawnPoints {
	/**
	 * 블록을 바꿀 때 이웃 블록 갱신 없이 (물이 흐르거나 모래가 떨어지지 않게) 클라이언트에만 알린다.
	 * 모양 갱신과 아이템 떨어짐도 막는다 (받침을 잃은 풀, 꽃 등이 아이템으로 떨어지지 않게).
	 */
	private static final int PLACE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE
			| Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;

	private SpawnPoints() {
	}

	private static SpawnPointData data(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(SpawnPointData.TYPE);
	}

	/** 부활 지역(= 부활 구역 바닥) 정사각형 한 변의 블록 수 (고정). */
	public static int size() {
		return RespawnConfig.ZONE_SIZE;
	}

	public static Optional<SpawnPoint> get(MinecraftServer server, ZoneTeam team) {
		return Optional.ofNullable(data(server).points.get(team));
	}

	public static Map<ZoneTeam, SpawnPoint> all(MinecraftServer server) {
		return Map.copyOf(data(server).points);
	}

	/**
	 * 바닥이 지금 크기와 다르게 깔려 있거나 발코니 아래가 채워지지 않았거나 세 면 벽이 있는 포인트(예전에 설치한 월드)는 원래 블록으로 되돌리고
	 * 지금 방식으로 다시 짓는다.
	 * 서버가 켜질 때 부른다.
	 */
	static void refitFloors(MinecraftServer server) {
		SpawnPointData data = data(server);
		int half = size() / 2;
		boolean changed = false;
		for (ZoneTeam team : ZoneTeam.values()) {
			SpawnPoint point = data.points.get(team);
			if (point == null || point.floor().isEmpty()) {
				continue;
			}
			int reach = point.floor().stream().mapToInt(block -> Math.max(
					Math.abs(block.pos().getX() - point.floorCenter().getX()),
					Math.abs(block.pos().getZ() - point.floorCenter().getZ()))).max().orElse(half);
			int lowest = point.floor().stream().mapToInt(block -> block.pos().getY()).min().orElse(0);
			boolean unfilled = point.balcony()
					&& lowest > point.floorCenter().getY() - (RespawnConfig.BALCONY_FLOOR_HEIGHT - 1);
			if (reach != half || unfilled || hasOldWalls(server, point)) {
				restore(server, point);
				data.points.put(team, place(server, team, point));
				changed = true;
			}
		}
		if (changed) {
			data.setDirty();
		}
	}

	/** 설치 (그 팀의 기존 포인트는 원래 블록으로 되돌리고 바뀐다). */
	public static void set(MinecraftServer server, ZoneTeam team, SpawnPoint point) {
		SpawnPointData data = data(server);
		SpawnPoint old = data.points.remove(team);
		if (old != null) {
			restore(server, old);
		}
		data.points.put(team, place(server, team, point));
		data.setDirty();
	}

	/** @return 삭제했으면 true (원래 없었으면 false) */
	public static boolean remove(MinecraftServer server, ZoneTeam team) {
		SpawnPointData data = data(server);
		SpawnPoint old = data.points.remove(team);
		if (old == null) {
			return false;
		}
		restore(server, old);
		data.setDirty();
		return true;
	}

	/** @return 삭제한 개수 */
	public static int clear(MinecraftServer server) {
		SpawnPointData data = data(server);
		int count = data.points.size();
		data.points.values().forEach(point -> restore(server, point));
		data.points.clear();
		data.setDirty();
		return count;
	}

	/** 바닥(발코니면 아래 채움과 위 빈 공간까지)을 짓고, 끼인 플레이어를 옮긴 뒤, 원래 블록을 기억한 포인트를 돌려준다. */
	private static SpawnPoint place(MinecraftServer server, ZoneTeam team, SpawnPoint point) {
		ServerLevel level = server.getLevel(point.dimension());
		if (level == null) {
			return point;
		}
		BlockState floorBlock = team.concrete();
		BlockState air = Blocks.AIR.defaultBlockState();
		BlockPos center = point.floorCenter();
		int half = size() / 2;
		int height = clearHeight(point);
		int depth = fillDepth(point);
		List<SpawnPoint.FloorBlock> originals = new ArrayList<>();
		for (int dx = -half; dx <= half; dx++) {
			for (int dz = -half; dz <= half; dz++) {
				for (int dy = -depth; dy <= height; dy++) {
					BlockPos pos = center.offset(dx, dy, dz);
					if (!level.isInWorldBounds(pos) || Zones.isZoneBlock(level, pos)) {
						continue;
					}
					BlockState state = dy < 0 ? RespawnConfig.BALCONY_FILL_BLOCK
							: dy == 0 ? floorBlock : air;
					BlockState before = level.getBlockState(pos);
					originals.add(new SpawnPoint.FloorBlock(pos, before));
					if (before != state) {
						level.setBlock(pos, state, PLACE_FLAGS);
					}
				}
			}
		}
		SafeSpots.unstickPlayers(level, area(point));
		return point.withFloor(originals);
	}

	/** 발코니 바닥 아래를 채우는 깊이: 기준 블록(1층 바닥) 바로 위까지 = dy -(바닥 높이 - 1) ~ -1. */
	private static int fillDepth(SpawnPoint point) {
		return point.balcony() ? RespawnConfig.BALCONY_FLOOR_HEIGHT - 1 : 0;
	}

	/** 바닥 위로 비우는 높이. */
	private static int clearHeight(SpawnPoint point) {
		return point.balcony() ? RespawnConfig.BALCONY_CLEAR_HEIGHT : 0;
	}

	/** 부활 구역이 차지하는 공간 (아래 채운 곳부터 바닥 위 비운 높이까지). */
	public static AABB area(SpawnPoint point) {
		int half = size() / 2;
		BlockPos center = point.floorCenter();
		return new AABB(center.getX() - half, center.getY() - fillDepth(point), center.getZ() - half,
				center.getX() + half + 1, center.getY() + clearHeight(point) + 1, center.getZ() + half + 1);
	}

	/**
	 * 예전 방식(세 면 벽)으로 지은 발코니인지. 예전 발코니는 네 모서리가 모두 벽이었으므로, 바닥 위 모서리 칸에
	 * 석재 벽돌이 있으면 예전 것으로 본다.
	 */
	private static boolean hasOldWalls(MinecraftServer server, SpawnPoint point) {
		ServerLevel level = server.getLevel(point.dimension());
		if (level == null || !point.balcony()) {
			return false;
		}
		int half = size() / 2;
		BlockPos corner = point.floorCenter().offset(half, 1, half);
		return level.getBlockState(corner).is(Blocks.STONE_BRICKS)
				&& level.getBlockState(point.floorCenter().offset(-half, 1, -half)).is(Blocks.STONE_BRICKS);
	}

	private static void restore(MinecraftServer server, SpawnPoint point) {
		ServerLevel level = server.getLevel(point.dimension());
		if (level == null) {
			return;
		}
		for (SpawnPoint.FloorBlock original : point.floor()) {
			if (level.getBlockState(original.pos()) != original.state()) {
				level.setBlock(original.pos(), original.state(), PLACE_FLAGS);
			}
		}
		SafeSpots.unstickPlayers(level, area(point));
	}
}

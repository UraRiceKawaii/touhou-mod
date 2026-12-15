package com.touhoumod.map;

import com.touhoumod.util.SafeSpots;
import com.touhoumod.zone.CaptureZone;
import com.touhoumod.zone.Zones;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Optional;

/**
 * 원래 블록을 저장하기 전에 지은 예전 크기의 1번 맵 (본체 x -41~41, z -39~39, 부활 구역 23×23, 벽 높이 14, 배리어 40칸)을
 * 찾아서 지운다.
 *
 * <p>찾기: 예전 맵이 설치한 점령지 A (29, -25)와 B (-11, -25)가 그 간격 그대로 남아 있으면 그 자리에 예전 맵이 있다고 본다.
 * <p>지우기: 원래 블록이 저장되어 있지 않으므로, 예전 맵이 건드린 칸(바닥 + 바깥 벽 칸, 1층 바닥 높이부터 40칸 위까지)을
 * 맵 바깥 기준 기둥({@link #REFERENCE_OFFSET_X}칸 서쪽)의 같은 높이 블록으로 채운다. 평평한 월드라면 원래대로 돌아오고,
 * 지형이 울퉁불퉁하면 기준 기둥의 지형이 복사된다.
 */
final class LegacyMapOne {
	/** 예전 맵 치수 (맵 좌표). 부활 구역 자리는 두 가지 버전 중 넓은 쪽(x 18~41)으로 잡는다. */
	private static final int BODY_HALF_X = 41;
	private static final int BODY_HALF_Z = 39;
	private static final int WING_MIN_X = 18;
	private static final int WING_MAX_X = 41;
	private static final int WING_FAR_Z = 63;
	/** 예전 맵이 위로 건드린 높이 (벽 14 + 배리어, 안쪽 비우기 모두 40칸까지). */
	private static final int TOP = 40;
	/** 예전 점령지 A, B 중심 (맵 좌표). */
	private static final int A_X = 29, A_Z = -25;
	private static final int B_X = -11, B_Z = -25;
	/** 원래 지형을 가져올 기준 기둥: 맵 중심에서 서쪽으로 이만큼 (예전 맵 바깥). */
	private static final int REFERENCE_OFFSET_X = 50;

	/** 예전 맵 자리: 맵 좌표 (0, 0)의 월드 x, z와 1층 바닥 높이. */
	record Site(ResourceKey<Level> dimension, int originX, int floorY, int originZ) {
	}

	private LegacyMapOne() {
	}

	/** 남아 있는 점령지로 예전 맵 자리를 찾는다. */
	static Optional<Site> find(MinecraftServer server) {
		List<CaptureZone> zones = Zones.all(server);
		for (CaptureZone a : zones) {
			BlockPos c = a.center();
			int ox = c.getX() - A_X;
			int oz = c.getZ() - A_Z;
			BlockPos b = new BlockPos(ox + B_X, c.getY(), oz + B_Z);
			for (CaptureZone other : zones) {
				if (other != a && other.dimension() == a.dimension() && other.center().equals(b)) {
					return Optional.of(new Site(a.dimension(), ox, c.getY(), oz));
				}
			}
		}
		return Optional.empty();
	}

	/** 예전 맵이 건드린 칸인지 (바닥 또는 바깥 벽, 맵 좌표). */
	private static boolean touched(int x, int z) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (isFloor(x + dx, z + dz)) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean isFloor(int x, int z) {
		boolean body = Math.abs(x) <= BODY_HALF_X && Math.abs(z) <= BODY_HALF_Z;
		boolean blue = x >= WING_MIN_X && x <= WING_MAX_X && z >= -WING_FAR_Z && z < -BODY_HALF_Z;
		boolean red = -x >= WING_MIN_X && -x <= WING_MAX_X && -z >= -WING_FAR_Z && -z < -BODY_HALF_Z;
		return body || blue || red;
	}

	/**
	 * 예전 맵 블록을 기준 기둥의 지형으로 되돌린다. 점령지와 부활 포인트는 먼저 지워져 있어야 한다.
	 *
	 * @return 바꾼 블록 수
	 */
	static int clear(MinecraftServer server, Site site) {
		ServerLevel level = server.getLevel(site.dimension());
		if (level == null) {
			return 0;
		}
		int y0 = site.floorY();
		BlockState[] reference = new BlockState[TOP + 1];
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		for (int dy = 0; dy <= TOP; dy++) {
			cursor.set(site.originX() - REFERENCE_OFFSET_X, y0 + dy, site.originZ());
			reference[dy] = level.getBlockState(cursor);
		}
		int changed = 0;
		for (int x = -BODY_HALF_X - 1; x <= BODY_HALF_X + 1; x++) {
			for (int z = -WING_FAR_Z - 1; z <= WING_FAR_Z + 1; z++) {
				if (!touched(x, z)) {
					continue;
				}
				for (int dy = 0; dy <= TOP; dy++) {
					cursor.set(site.originX() + x, y0 + dy, site.originZ() + z);
					if (level.isInWorldBounds(cursor) && level.getBlockState(cursor) != reference[dy]) {
						level.setBlock(cursor, reference[dy], Block.UPDATE_CLIENTS);
						changed++;
					}
				}
			}
		}
		SafeSpots.unstickPlayers(level, new AABB(
				site.originX() - BODY_HALF_X - 1, y0, site.originZ() - WING_FAR_Z - 1,
				site.originX() + BODY_HALF_X + 2, y0 + TOP + 1, site.originZ() + WING_FAR_Z + 2));
		return changed;
	}
}

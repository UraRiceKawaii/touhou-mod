package com.touhoumod.skill;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/** 바닥 높이 찾기. 서버와 클라이언트가 같이 쓴다 (요석 위치, 집중 돌파 표시를 지형에 맞추기). */
public final class Floors {
	private static final double EPSILON = 1.0E-4;

	private Floors() {
	}

	/** 블록 pos에서 (x, z)를 덮는 충돌 모양의 윗면 높이. 없거나 배리어면 NaN. */
	public static double top(Level level, BlockPos pos, double x, double z) {
		BlockState state = level.getBlockState(pos);
		double best = Double.NaN;
		if (state.isAir() || state.is(Blocks.BARRIER)) {
			return best;
		}
		for (AABB box : state.getCollisionShape(level, pos).toAabbs()) {
			boolean covers = x >= pos.getX() + box.minX - EPSILON && x <= pos.getX() + box.maxX + EPSILON
					&& z >= pos.getZ() + box.minZ - EPSILON && z <= pos.getZ() + box.maxZ + EPSILON;
			if (covers && (Double.isNaN(best) || pos.getY() + box.maxY > best)) {
				best = pos.getY() + box.maxY;
			}
		}
		return best;
	}

	/**
	 * (x, z)에서 y와 높이가 가장 비슷한 바닥의 윗면 높이. 머리 위로 headroom만큼 빈 곳만 바닥으로 친다.
	 * 맵 바깥 담장(위로 배리어가 이어진 벽)과 배리어 위는 뺀다. 바닥이 없으면 NaN.
	 */
	public static double nearestFloor(Level level, double x, double z, double y, double headroom) {
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(Mth.floor(x), 0, Mth.floor(z));
		double best = Double.NaN;
		for (int blockY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, cursor.getX(), cursor.getZ());
				blockY >= level.getMinY(); blockY--) {
			cursor.setY(blockY);
			if (level.getBlockState(cursor).is(Blocks.BARRIER)) {
				return best; // 이 아래는 모두 담장
			}
			double top = top(level, cursor, x, z);
			if (Double.isNaN(top) || !Double.isNaN(best) && Math.abs(top - y) >= Math.abs(best - y)) {
				continue;
			}
			AABB above = new AABB(x - EPSILON, top + EPSILON, z - EPSILON, x + EPSILON, top + headroom, z + EPSILON);
			if (level.noCollision(above)) {
				best = top;
			}
		}
		return best;
	}
}

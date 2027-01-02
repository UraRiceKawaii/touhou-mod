package com.touhoumod.skill;

import com.touhoumod.respawn.SpawnZones;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 뛰어올라 설 자리 조준 (호시노 집중 돌파): 바닥을 보면 그 자리, 벽을 보면 그 벽 위쪽에서 처음 설 수 있는 바닥.
 *
 * <ul>
 *   <li>벽: 맞은 벽 칸과 그 바로 안쪽 한 칸을 함께, 조준한 높이부터 위로 살핀다 (성벽이면 성벽 위, 건물 벽이면 위층).
 *       그보다 뒤쪽 바닥은 보지 않으므로 벽을 넘어가지 못한다.</li>
 *   <li>맵 바깥 담장(위로 배리어가 이어진 벽)과 배리어 위, 상대 부활 지역, 개인전 경계 밖, 사거리 밖, 천장, 하늘은 고를 수 없다.</li>
 * </ul>
 */
public final class LedgeAim {
	private static final double EPSILON = 1.0E-4;
	/** 벽 옆에 바짝 붙은 바닥을 골랐을 때 몸이 들어가게 옮겨 보는 거리. */
	private static final double[] NUDGES = {0.0, 0.1, 0.2, 0.31};

	private LedgeAim() {
	}

	/** 지금 조준한 곳의 착지 위치 (발). 고를 수 없는 곳이면 null. */
	public static Vec3 aim(ServerPlayer player, double range) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getViewVector(1.0f).normalize().scale(range));
		ServerLevel level = player.level();
		BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
				player));
		if (hit.getType() != HitResult.Type.BLOCK || hit.isInside() || underBarrier(level, hit.getBlockPos())) {
			return null;
		}
		return switch (hit.getDirection()) {
			case DOWN -> null;
			case UP -> fit(player, hit.getLocation());
			default -> ledge(player, hit, eye, range);
		};
	}

	/** 벽 위쪽에서 처음 설 수 있는 바닥. */
	private static Vec3 ledge(ServerPlayer player, BlockHitResult hit, Vec3 eye, double range) {
		ServerLevel level = player.level();
		Direction inward = hit.getDirection().getOpposite();
		BlockPos wall = hit.getBlockPos();
		BlockPos inside = wall.relative(inward);
		BlockPos[] columns = underBarrier(level, inside) ? new BlockPos[] {wall} : new BlockPos[] {wall, inside};
		Vec3 at = hit.getLocation();
		int highest = Math.min(level.getMaxY(), (int) Math.floor(eye.y + range));
		for (int y = (int) Math.floor(at.y) - 1; y <= highest; y++) {
			for (BlockPos column : columns) {
				// 벽을 따라서는 조준한 자리 그대로, 안쪽으로는 칸 가운데
				double x = inward.getStepX() != 0 ? column.getX() + 0.5 : at.x;
				double z = inward.getStepZ() != 0 ? column.getZ() + 0.5 : at.z;
				double top = top(level, new BlockPos(column.getX(), y, column.getZ()), x, z);
				if (Double.isNaN(top) || top < at.y - EPSILON) {
					continue;
				}
				Vec3 feet = fit(player, new Vec3(x, top, z));
				if (feet != null) {
					return feet.distanceTo(eye) <= range ? feet : null;
				}
			}
		}
		return null;
	}

	/** 블록 pos에서 (x, z)를 덮는 충돌 모양의 윗면 높이. 없거나 배리어면 NaN. */
	private static double top(Level level, BlockPos pos, double x, double z) {
		BlockState state = level.getBlockState(pos);
		double best = Double.NaN;
		if (state.is(Blocks.BARRIER)) {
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

	/** feet에 설 수 있으면 그 자리, 옆 벽에 걸리면 조금 옮긴 자리. 없으면 null. */
	private static Vec3 fit(ServerPlayer player, Vec3 feet) {
		for (double nudge : NUDGES) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (nudge == 0.0 && (dx != 0 || dz != 0)) {
						continue;
					}
					Vec3 at = feet.add(dx * nudge, 0.0, dz * nudge);
					if (canStand(player, at)) {
						return at;
					}
				}
			}
		}
		return null;
	}

	/** 선 자세로 feet에 설 수 있는지: 몸이 블록에 걸리지 않고, 발밑에 배리어가 아닌 바닥이 있고, 들어갈 수 있는 곳. */
	public static boolean canStand(ServerPlayer player, Vec3 feet) {
		ServerLevel level = player.level();
		AABB body = player.getDimensions(Pose.STANDING).makeBoundingBox(feet);
		if (!level.noCollision(player, body.deflate(EPSILON)) || SpawnZones.blocks(player, body)) {
			return false;
		}
		BlockPos below = BlockPos.containing(feet.x, feet.y - 0.01, feet.z);
		for (BlockPos pos : new BlockPos[] {below, below.below()}) { // 울타리처럼 한 칸보다 높은 블록은 아래 칸에 있다
			double top = top(level, pos, feet.x, feet.z);
			if (!Double.isNaN(top) && Math.abs(top - feet.y) < 0.01) {
				return !underBarrier(level, pos);
			}
		}
		return false;
	}

	/**
	 * (x, z)에서 y와 높이가 가장 비슷한 바닥의 윗면 높이. 머리 위로 headroom만큼 빈 곳만 바닥으로 친다.
	 * 맵 바깥 담장(위로 배리어가 이어진 벽)과 배리어 위는 뺀다. 바닥이 없으면 NaN. 클라이언트에서도 쓴다 (요석 위치 표시).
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

	/** 이 칸 위쪽에 배리어가 있는지 (맵 바깥 담장). */
	private static boolean underBarrier(ServerLevel level, BlockPos pos) {
		BlockPos.MutableBlockPos cursor = pos.mutable();
		for (int y = pos.getY(); y <= level.getMaxY(); y++) {
			if (level.getBlockState(cursor.setY(y)).is(Blocks.BARRIER)) {
				return true;
			}
		}
		return false;
	}
}

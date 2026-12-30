package com.touhoumod.ffa;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 월드에서 "디딜 수 있는 자리"를 판정한다. 자리 = 플레이어 발이 들어가는 블록.
 * <ul>
 *   <li>아래 블록에 설 수 있다 (윗면이 단단하거나 반 블록 이상 높이의 충돌 모양).</li>
 *   <li>발과 머리 자리(2블록)가 비어 있다 (카펫, 눈 한 겹처럼 아주 낮은 것은 괜찮음).</li>
 *   <li>물, 용암이 없고, 불, 마그마, 선인장, 가루눈, 거미줄처럼 다치거나 갇히는 블록이 없다.</li>
 * </ul>
 * 걸어서 이어지는지(막힌 방, 지붕 제외)는 {@link FfaPlanner#mainArea}가 따로 본다.
 */
public final class FfaSpots {
	/** 발 자리에 있어도 되는 충돌 모양의 최대 높이 (카펫 0.0625, 눈 한 겹 0.125). */
	private static final double LOW_OBSTACLE = 0.25;
	/** 안전한 자리를 찾을 때 둘러보는 거리 (블록). */
	private static final int SAFE_SEARCH = 3;

	private FfaSpots() {
	}

	/** 이 자리에 설 수 있는지. */
	public static boolean standable(Level level, BlockPos feet) {
		if (level.isOutsideBuildHeight(feet.getY() - 1) || level.isOutsideBuildHeight(feet.getY() + 1)) {
			return false;
		}
		BlockPos floorPos = feet.below();
		BlockState floor = level.getBlockState(floorPos);
		if (floor.isAir() || hazard(floor) || !floor.getFluidState().isEmpty()) {
			return false;
		}
		if (!floor.isFaceSturdy(level, floorPos, Direction.UP)) {
			VoxelShape shape = floor.getCollisionShape(level, floorPos);
			if (shape.isEmpty() || shape.max(Direction.Axis.Y) < 0.5) {
				return false;
			}
		}
		BlockState body = level.getBlockState(feet);
		BlockState head = level.getBlockState(feet.above());
		return clear(level, feet, body, LOW_OBSTACLE) && clear(level, feet.above(), head, 0.0);
	}

	private static boolean clear(Level level, BlockPos pos, BlockState state, double allowedHeight) {
		if (state.isAir()) {
			return true;
		}
		if (hazard(state) || !state.getFluidState().isEmpty()) {
			return false;
		}
		VoxelShape shape = state.getCollisionShape(level, pos);
		return shape.isEmpty() || shape.max(Direction.Axis.Y) <= allowedHeight;
	}

	/** 다치거나 갇히는 블록. */
	private static boolean hazard(BlockState state) {
		return state.is(BlockTags.FIRE) || state.is(BlockTags.CAMPFIRES) || state.is(BlockTags.PORTALS)
				|| state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS) || state.is(Blocks.SWEET_BERRY_BUSH)
				|| state.is(Blocks.WITHER_ROSE) || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.POINTED_DRIPSTONE)
				|| state.is(Blocks.LAVA_CAULDRON) || state.is(Blocks.COBWEB) || state.is(Blocks.LAVA)
				|| state.is(Blocks.WATER);
	}

	/** 이 자리에 섰을 때 발 높이 (반 블록 바닥이면 그만큼 낮게, 카펫이면 그만큼 높게). */
	public static Vec3 standPos(Level level, BlockPos feet) {
		double y = feet.getY();
		BlockState body = level.getBlockState(feet);
		VoxelShape bodyShape = body.getCollisionShape(level, feet);
		if (!bodyShape.isEmpty()) {
			y += bodyShape.max(Direction.Axis.Y);
		} else {
			BlockPos floorPos = feet.below();
			VoxelShape floorShape = level.getBlockState(floorPos).getCollisionShape(level, floorPos);
			if (!floorShape.isEmpty()) {
				y = floorPos.getY() + floorShape.max(Direction.Axis.Y);
			}
		}
		return new Vec3(feet.getX() + 0.5, y, feet.getZ() + 0.5);
	}

	/**
	 * 순간이동해도 안전한 자리: 이 자리에 설 수 있으면 그대로, 아니면 가까운({@value #SAFE_SEARCH}블록 안) 설 수 있는
	 * 자리. 없으면 이 자리.
	 */
	public static BlockPos safeNear(Level level, BlockPos feet) {
		if (standable(level, feet)) {
			return feet;
		}
		BlockPos best = null;
		double bestSqr = Double.MAX_VALUE;
		for (BlockPos p : BlockPos.betweenClosed(feet.offset(-SAFE_SEARCH, -SAFE_SEARCH, -SAFE_SEARCH),
				feet.offset(SAFE_SEARCH, SAFE_SEARCH, SAFE_SEARCH))) {
			double sqr = p.distSqr(feet);
			if (sqr < bestSqr && standable(level, p)) {
				bestSqr = sqr;
				best = p.immutable();
			}
		}
		return best != null ? best : feet;
	}

	/** 거점 원(반지름 {@link FfaConfig#ZONE_RADIUS}) 안에서 비슷한 높이로 걸을 수 있는 자리의 비율 (직접 설치 경고용). */
	public static double coverage(Level level, BlockPos center) {
		int r = FfaConfig.ZONE_RADIUS;
		int band = FfaConfig.ZONE_HEIGHT_BAND;
		Set<Long> cells = new HashSet<>();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				if (dx * dx + dz * dz > r * r) {
					continue;
				}
				for (int dy = -band; dy <= band; dy++) {
					p.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
					if (standable(level, p)) {
						cells.add(FfaPlanner.key(p.getX(), p.getY(), p.getZ()));
						break;
					}
				}
			}
		}
		return FfaPlanner.coverage(cells, new FfaPlanner.Pt(center.getX(), center.getY(), center.getZ()), r, band);
	}

	/**
	 * 직접 설치한 자리가 자동 조건에 맞지 않는 이유 (맞으면 빈 목록). 경고만 하고 설치는 된다.
	 *
	 * @param self 옮기는 중이면 그 자신 (거리 비교에서 뺌), 아니면 null
	 */
	public static List<Component> problems(MinecraftServer server, Level level, FfaPoint.Kind kind, BlockPos pos,
			FfaPoint self) {
		List<Component> problems = new ArrayList<>();
		Optional<FfaArena> arena = FfaArenas.arena(server);
		if (arena.isEmpty()) {
			problems.add(Component.translatable("message.touhoumod.ffa.warn.no_arena"));
		} else if (!arena.get().dimension().equals(level.dimension()) || !arena.get().contains(pos)) {
			problems.add(Component.translatable("message.touhoumod.ffa.warn.outside"));
		}
		if (!standable(level, pos)) {
			problems.add(Component.translatable("message.touhoumod.ffa.warn.not_standable"));
		}
		if (kind == FfaPoint.Kind.ZONE) {
			double coverage = coverage(level, pos);
			if (coverage < FfaConfig.ZONE_MIN_COVERAGE) {
				problems.add(Component.translatable("message.touhoumod.ffa.warn.zone_coverage",
						Math.round(coverage * 100), Math.round(FfaConfig.ZONE_MIN_COVERAGE * 100)));
			}
			for (FfaPoint other : FfaArenas.points(server, FfaPoint.Kind.ZONE)) {
				if (other.equals(self)) {
					continue;
				}
				double distance = Math.sqrt(other.pos().distSqr(pos));
				if (distance < FfaConfig.ZONE_MIN_DISTANCE) {
					problems.add(Component.translatable("message.touhoumod.ffa.warn.zone_close",
							FfaArenas.label(server, other), Math.round(distance),
							Math.round(FfaConfig.ZONE_MIN_DISTANCE)));
				}
			}
		} else {
			for (FfaPoint zone : FfaArenas.points(server, FfaPoint.Kind.ZONE)) {
				if (horizontal(zone.pos(), pos) < FfaConfig.ZONE_RADIUS + FfaConfig.SPAWN_ZONE_MARGIN
						&& Math.abs(zone.pos().getY() - pos.getY()) <= 6) {
					problems.add(Component.translatable("message.touhoumod.ffa.warn.spawn_in_zone",
							FfaArenas.label(server, zone)));
				}
			}
		}
		return problems;
	}

	static double horizontal(BlockPos a, BlockPos b) {
		double dx = a.getX() - b.getX();
		double dz = a.getZ() - b.getZ();
		return Math.sqrt(dx * dx + dz * dz);
	}
}

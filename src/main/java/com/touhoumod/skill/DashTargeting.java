package com.touhoumod.skill;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/**
 * 공통 돌진의 방향과 거리를 정한다.
 *
 * <ul>
 *   <li>땅 + 수평보다 위를 봄, 또는 공중: 바라보는 방향 그대로(위아래 포함). 커서가 가리키는 블록이 사거리 안이면 그 지점까지.</li>
 *   <li>땅 + 수평이거나 아래를 봄: 높이는 그대로 수평으로만. 커서가 가리키는 바닥이 사거리 안이면 그 지점까지.</li>
 *   <li>커서가 생명체를 가리키면 {@link EntityMode}에 따라 앞에서 멈춤 / 통과 / 무시.</li>
 *   <li>지형 따라가기 돌진({@link DashSkill#followTerrain()}): 위 규칙 대신 항상 수평, 거리는 사거리 그대로.</li>
 * </ul>
 * 실제 이동 중 벽이나 땅에 막히는 것은 {@link DashManager}가 처리한다.
 */
public final class DashTargeting {
	/** 커서가 플레이어나 몹을 가리킬 때의 동작. */
	public enum EntityMode {
		/** 대상 바로 앞까지만 이동 */
		STOP_BEFORE,
		/** 대상을 뚫고 대상 뒤쪽까지 이동 (최대 사거리 안에서) */
		PASS_THROUGH,
		/** 대상이 없는 것처럼 처리 */
		IGNORE
	}

	/**
	 * 돌진 계획: 이동 방향(단위 벡터)과 이동 거리.
	 * stopTarget: {@link EntityMode#STOP_BEFORE}로 앞에서 멈출 대상 (없으면 null). 돌진 중 이 대상이 경로에 들어오면
	 * 그 앞에서 멈춘다 ({@link DashManager}).
	 */
	public record Plan(Vec3 direction, double distance, LivingEntity stopTarget) {
	}

	/** 대상 앞에서 멈출 때, 대상 히트박스와 남겨 둘 여유 거리. */
	private static final double GAP = 0.05;
	/** 수평 돌진에서 커서 지점을 찾을 때 쏘는 광선의 최대 길이. */
	private static final double MAX_PROBE = 128.0;

	private DashTargeting() {
	}

	public static Plan plan(ServerPlayer player, double maxRange, EntityMode mode) {
		return plan(player, maxRange, mode, false);
	}

	/**
	 * followTerrain(지형 따라가기)이면 시선의 위아래와 상관없이 항상 수평 방향, 거리는 사거리 그대로다
	 * (커서가 가리키는 블록으로 줄이지 않는다. 턱은 타고 올라가고 높은 벽은 {@link DashManager}가 멈춘다).
	 * 커서가 생명체를 가리키면 {@link EntityMode}는 그대로 적용된다.
	 */
	public static Plan plan(ServerPlayer player, double maxRange, EntityMode mode, boolean followTerrain) {
		Vec3 look = player.getLookAngle().normalize();
		if (followTerrain) {
			return horizontalPlan(player, look, maxRange, mode, false);
		}
		boolean lookingUp = look.y > 1.0E-3; // 수평보다 위
		if (player.onGround() && !lookingUp) {
			return horizontalPlan(player, look, maxRange, mode, true);
		}
		return directPlan(player, look, maxRange, mode);
	}

	/** 바라보는 방향 그대로 이동. 거리는 눈에서 커서 지점까지의 거리로 잰다. */
	private static Plan directPlan(ServerPlayer player, Vec3 look, double maxRange, EntityMode mode) {
		ServerLevel level = player.level();
		Vec3 eye = player.getEyePosition();
		double radius = player.getBbWidth() / 2.0;
		double probe = maxRange + radius + 1.0;
		Vec3 end = eye.add(look.scale(probe));

		double blockDist = blockHitDistance(player, eye, end);
		double distance = Math.min(maxRange, blockDist);
		LivingEntity stopTarget = null;

		if (mode != EntityMode.IGNORE) {
			Optional<Hit> hit = firstEntity(level, player, eye, end, radius, Math.min(blockDist, maxRange + radius));
			if (hit.isPresent()) {
				if (mode == EntityMode.STOP_BEFORE) {
					stopTarget = hit.get().target();
				}
				distance = switch (mode) {
					case STOP_BEFORE -> hit.get().entry() - GAP;
					case PASS_THROUGH -> Math.min(Math.min(maxRange, blockDist), hit.get().exit() + GAP);
					case IGNORE -> distance;
				};
			}
		}
		return new Plan(look, Math.max(0.0, distance), stopTarget);
	}

	/**
	 * 수평으로만 이동. cursorLimitsDistance면 거리는 발에서 커서 지점까지의 수평 거리로 잰다 (사거리 안일 때).
	 */
	private static Plan horizontalPlan(ServerPlayer player, Vec3 look, double maxRange, EntityMode mode,
			boolean cursorLimitsDistance) {
		ServerLevel level = player.level();
		Vec3 horizontal = new Vec3(look.x, 0.0, look.z);
		double horizontalLength = horizontal.length();
		Vec3 direction;
		if (horizontalLength < 1.0E-4) {
			// 거의 바로 아래를 보면 몸이 향한 방향을 쓴다
			float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
			direction = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		} else {
			direction = horizontal.scale(1.0 / horizontalLength);
		}

		// 커서 광선: 수평 거리가 사거리를 넘을 때까지는 쏴 본다
		Vec3 eye = player.getEyePosition();
		double radius = player.getBbWidth() / 2.0;
		double probe = Math.min(MAX_PROBE, (maxRange + radius + 1.0) / Math.max(horizontalLength, 0.01));
		Vec3 end = eye.add(look.scale(probe));
		Vec3 feet = player.position();

		BlockHitResult blockHit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		double blockRayDist = blockHit.getType() == HitResult.Type.MISS ? Double.MAX_VALUE : eye.distanceTo(blockHit.getLocation());
		double distance = maxRange;
		LivingEntity stopTarget = null;
		if (cursorLimitsDistance && blockHit.getType() != HitResult.Type.MISS) {
			distance = Math.min(maxRange, horizontalDistance(feet, blockHit.getLocation()));
		}

		if (mode != EntityMode.IGNORE) {
			Optional<Hit> cursorHit = firstEntity(level, player, eye, end, 0.0, blockRayDist);
			if (cursorHit.isPresent()) {
				// 커서가 가리킨 대상을, 수평으로 움직이는 내 몸 기준으로 다시 잰다
				AABB box = cursorHit.get().target().getBoundingBox().inflate(radius, 0.0, radius);
				Optional<double[]> span = horizontalSpan(box, feet, direction);
				if (span.isPresent() && span.get()[0] <= maxRange) {
					if (mode == EntityMode.STOP_BEFORE) {
						stopTarget = cursorHit.get().target();
					}
					distance = switch (mode) {
						case STOP_BEFORE -> span.get()[0] - GAP;
						case PASS_THROUGH -> Math.min(maxRange, span.get()[1] + GAP);
						case IGNORE -> distance;
					};
				}
			}
		}
		return new Plan(direction, Math.max(0.0, distance), stopTarget);
	}

	private static double blockHitDistance(ServerPlayer player, Vec3 from, Vec3 to) {
		BlockHitResult hit = player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		return hit.getType() == HitResult.Type.MISS ? Double.MAX_VALUE : from.distanceTo(hit.getLocation());
	}

	private static double horizontalDistance(Vec3 a, Vec3 b) {
		double dx = b.x - a.x;
		double dz = b.z - a.z;
		return Math.sqrt(dx * dx + dz * dz);
	}

	/** 광선에 맞은 생명체와 그 히트박스에 들어가고 나오는 거리. */
	private record Hit(LivingEntity target, double entry, double exit) {
	}

	/**
	 * from→to 광선이 처음 맞히는 생명체. 히트박스는 inflate만큼 키워서 잰다 (내 몸 두께 반영).
	 * 들어가는 거리가 maxEntry를 넘는 대상은 무시한다.
	 */
	private static Optional<Hit> firstEntity(ServerLevel level, ServerPlayer player, Vec3 from, Vec3 to,
			double inflate, double maxEntry) {
		AABB search = new AABB(from, to).inflate(1.0 + inflate);
		Hit best = null;
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, search,
				e -> SkillTargets.isValidTarget(e, player) && e.isPickable())) {
			AABB box = e.getBoundingBox().inflate(e.getPickRadius() + inflate);
			double entry;
			if (box.contains(from)) {
				entry = 0.0;
			} else {
				Optional<Vec3> in = box.clip(from, to);
				if (in.isEmpty()) {
					continue;
				}
				entry = from.distanceTo(in.get());
			}
			if (entry > maxEntry || (best != null && entry >= best.entry())) {
				continue;
			}
			double exit = box.clip(to, from).map(out -> from.distanceTo(out)).orElse(entry);
			best = new Hit(e, entry, exit);
		}
		return Optional.ofNullable(best);
	}

	/** 수평면에서 feet부터 direction으로 가는 반직선이 box에 들어가고 나오는 거리 [들어감, 나옴]. */
	private static Optional<double[]> horizontalSpan(AABB box, Vec3 feet, Vec3 direction) {
		double tMin = 0.0;
		double tMax = Double.MAX_VALUE;
		double[][] axes = {
				{feet.x, direction.x, box.minX, box.maxX},
				{feet.z, direction.z, box.minZ, box.maxZ}
		};
		for (double[] a : axes) {
			double origin = a[0];
			double dir = a[1];
			if (Math.abs(dir) < 1.0E-9) {
				if (origin < a[2] || origin > a[3]) {
					return Optional.empty();
				}
				continue;
			}
			double t1 = (a[2] - origin) / dir;
			double t2 = (a[3] - origin) / dir;
			tMin = Math.max(tMin, Math.min(t1, t2));
			tMax = Math.min(tMax, Math.max(t1, t2));
		}
		return tMin <= tMax ? Optional.of(new double[]{tMin, tMax}) : Optional.empty();
	}
}

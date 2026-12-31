package com.touhoumod.skill;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.UnconsciousGazes;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.GazeEyeVisual;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.fx.UltimateFx;
import com.touhoumod.util.Ticks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/**
 * 커서로 가리킨 상대 한 명에게 거는 저주 (궁극기, 시전 시간과 컷신 없음, 코이시 "지금 당신의 곁으로 갈게").
 *
 * <ul>
 *   <li>대상: 시선 {@code range}블록 안, 벽에 가리지 않은 상대. 커서 근처의 상대도 히트박스를 {@code aimTolerance}만큼
 *       넓혀서 잡고, 여럿이면 커서(시선)에 가장 가까운 한 명. 대상이 없으면 발동하지 않는다 (게이지 그대로, 이름도 안 뜸).</li>
 *   <li>대상에게 {@code durationSeconds}초 동안 무의식의 시선 ({@link UnconsciousGazes}: 걷기 속도 감소, 공격 속도 고정, 침묵).</li>
 *   <li>이펙트(궁극기 공통 규칙대로 모두에게): 대상 주변에 감기는 실 파티클, 머리 위의 큰 눈 ({@link GazeEyeVisual},
 *       클라이언트가 그림, 누가 걸렸는지는 StatusMarkers), 당한 본인 화면 연출 (클라이언트).</li>
 * </ul>
 */
public final class GazeCurseSkill implements Skill {
	/**
	 * 이펙트 설정.
	 *
	 * @param eye            머리 위의 큰 눈과 당한 본인 화면 연출 (클라이언트가 그림)
	 * @param castSound      쓰는 순간 시전자 위치의 소리
	 * @param curseSound     쓰는 순간 대상 위치의 소리
	 * @param threads        대상 주변에 감기는 실 파티클 (density = 실 한 가닥에 한 번에 찍는 점 수)
	 * @param strands        실 가닥 수
	 * @param threadInterval 실 파티클 간격 (틱)
	 * @param threadRadius   몸 둘레에서 실까지 거리 (블록)
	 * @param turnsPerSecond 실이 감기며 도는 속도 (초당 바퀴)
	 */
	public record Effects(GazeEyeVisual eye, SoundLayers castSound, SoundLayers curseSound, List<ParticleFx> threads,
			int strands, int threadInterval, double threadRadius, double turnsPerSecond) {
	}

	/** 머리 위의 큰 눈 모습 (클라이언트가 그릴 때 쓴다). 한 가지 모습만 쓴다. */
	private static GazeEyeVisual eyeVisual;

	private final double range;
	private final double aimTolerance;
	private final double durationSeconds;
	private final Effects fx;

	/**
	 * @param range           사거리 (블록)
	 * @param aimTolerance    커서 근처 판정 여유 (블록, 대상 히트박스를 이만큼 넓힘)
	 * @param durationSeconds 디버프 시간 (초)
	 */
	public GazeCurseSkill(double range, double aimTolerance, double durationSeconds, Effects fx) {
		this.range = range;
		this.aimTolerance = aimTolerance;
		this.durationSeconds = durationSeconds;
		this.fx = fx;
		FxVisual.register(fx.eye());
		if (eyeVisual != null && !eyeVisual.equals(fx.eye())) {
			throw new IllegalStateException("무의식의 시선 눈 모습은 하나만 쓸 수 있음: " + fx.eye().id());
		}
		eyeVisual = fx.eye();
	}

	/** 머리 위의 큰 눈 모습. 이 궁극기가 없으면 null. */
	public static GazeEyeVisual eyeVisual() {
		return eyeVisual;
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(durationSeconds);
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		ServerLevel level = context.level();
		LivingEntity target = aimedTarget(player).orElse(null);
		if (target == null) {
			return false; // 대상이 없으면 발동하지 않는다 (게이지 그대로)
		}
		UnconsciousGazes.apply(target, durationSeconds);
		if (!target.hasEffect(ModEffects.UNCONSCIOUS_GAZE)) {
			return false;
		}
		fx.castSound().play(level, player.position());
		fx.curseSound().play(level, target.position());
		SkillTasks.add(new ThreadTask(level, target, Ticks.fromSecondsAtLeastOne(durationSeconds)));
		return true;
	}

	/** 커서로 가리킨 상대 (사거리 안, 벽에 가리지 않음, 커서 근처 여유 포함, 시선에 가장 가까운 한 명). */
	private Optional<LivingEntity> aimedTarget(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle().normalize();
		Vec3 end = eye.add(look.scale(range));
		AABB search = new AABB(eye, end).inflate(aimTolerance + 1.0);
		LivingEntity best = null;
		double bestScore = Double.MAX_VALUE;
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, search,
				e -> SkillTargets.isValidTarget(e, player))) {
			AABB box = e.getBoundingBox();
			Optional<Vec3> hit = box.inflate(aimTolerance).clip(eye, end);
			if (hit.isEmpty() && !box.inflate(aimTolerance).contains(eye)) {
				continue;
			}
			if (!visible(player, eye, e)) {
				continue; // 벽 너머는 안 된다
			}
			// 커서에 얼마나 가까운지: 시선과 몸 가운데 사이 거리 (히트박스 안을 직접 가리키면 0)
			Vec3 center = box.getCenter();
			double along = Math.max(0.0, center.subtract(eye).dot(look));
			double score = box.clip(eye, end).isPresent() ? 0.0 : center.distanceTo(eye.add(look.scale(along)));
			score += along * 1.0E-3; // 같으면 가까운 쪽
			if (score < bestScore) {
				bestScore = score;
				best = e;
			}
		}
		return Optional.ofNullable(best);
	}

	/** 눈에서 대상의 눈 높이나 몸 가운데까지 블록에 막히지 않는지. */
	private static boolean visible(ServerPlayer player, Vec3 eye, LivingEntity target) {
		for (Vec3 point : new Vec3[]{target.getEyePosition(), target.getBoundingBox().getCenter()}) {
			if (player.level().clip(new ClipContext(eye, point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
					player)).getType() == HitResult.Type.MISS) {
				return true;
			}
		}
		return false;
	}

	/** 디버프 동안 대상 주변에 감기는 보라색 실. 효과가 먼저 풀리면(사망 등) 바로 멈춘다. */
	private final class ThreadTask implements SkillTasks.Task {
		private final ServerLevel level;
		private final LivingEntity target;
		private final int totalTicks;
		private int age;

		ThreadTask(ServerLevel level, LivingEntity target, int totalTicks) {
			this.level = level;
			this.target = target;
			this.totalTicks = totalTicks;
		}

		@Override
		public boolean tick(MinecraftServer server) {
			age++;
			if (age > totalTicks || target.isRemoved() || !target.isAlive() || target.level() != level
					|| !target.hasEffect(ModEffects.UNCONSCIOUS_GAZE)) {
				return true;
			}
			if (age % Math.max(1, fx.threadInterval()) != 0) {
				return false;
			}
			UltimateFx.run(this::draw); // 궁극기 이펙트: 모든 플레이어에게
			return false;
		}

		/** 실 가닥마다 몸을 휘감으며 위로 올라가는 짧은 나선 한 토막. */
		private void draw() {
			double height = target.getBbHeight();
			double turn = age / (double) Ticks.PER_SECOND * fx.turnsPerSecond() * Math.PI * 2.0;
			for (int s = 0; s < fx.strands(); s++) {
				double base = turn + Math.PI * 2.0 * s / fx.strands();
				// 가닥마다 높이가 위아래로 오가며 감긴다
				double rise = (Math.sin(turn * 0.5 + s * 1.7) * 0.5 + 0.5) * height;
				for (ParticleFx particle : fx.threads()) {
					if (particle.isNone()) {
						continue;
					}
					int points = Math.max(1, (int) Math.round(particle.density()));
					for (int i = 0; i < points; i++) {
						double a = base + i * 0.25;
						double y = rise + i * 0.06;
						UltimateFx.particles(level, particle.particle(), true,
								target.getX() + Math.cos(a) * fx.threadRadius(), target.getY() + Math.min(height, y),
								target.getZ() + Math.sin(a) * fx.threadRadius(), 1, 0.0, 0.0, 0.0, 0.0);
					}
				}
			}
		}
	}
}

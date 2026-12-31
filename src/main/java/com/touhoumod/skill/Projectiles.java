package com.touhoumod.skill;

import com.touhoumod.skill.fx.FxShapes;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.UltimateFx;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.shield.ProjectileShields;
import com.touhoumod.skill.tenshi.KeystonePillars;
import com.touhoumod.util.Ticks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 여러 캐릭터가 같이 쓰는 투사체. 엔티티를 만들지 않고 서버가 위치만 계산하며, 모습은 파티클로 그린다.
 *
 * <p><b>정확한 판정</b>: 매 틱 "이전 위치 → 새 위치" 구간 전체를 검사하므로 한 틱에 여러 블록을 이동해도
 * 대상이나 벽을 뚫고 지나가지 않는다.
 * <ul>
 *   <li>대상: 각 대상의 히트박스를 투사체 판정 크기의 절반만큼 키운 뒤, 이동 구간이 그 상자를 지나는지 본다.
 *       (투사체 상자가 지나간 자리와 히트박스가 겹치는지와 같다.) 맞은 대상은 가까운 순서로 처리한다.</li>
 *   <li>벽: 투사체 중심이 지나간 선이 블록에 막히는지 본다. 벽보다 뒤에 있는 대상은 맞지 않는다.</li>
 *   <li>시전자 자신은 맞지 않는다.</li>
 * </ul>
 *
 * <p>사용 예: {@code Projectiles.launch(context, 출발 위치, 방향, spec, 데미지, effects)}.
 * 바라보는 방향으로 하나 쏘는 스킬은 {@link ProjectileSkill}을 그대로 쓰면 된다.
 */
public final class Projectiles {
	/**
	 * 투사체 이펙트. 모습: 빛나는 머리 + 지나간 자리에 잠깐 남는 꼬리 + 반짝이 입자. 맞으면 작게 터진다.
	 *
	 * @param launchSound  발사 소리
	 * @param headColor    머리 색 (0xRRGGBB)
	 * @param headSize     머리 크기 (반경, 블록). 머리는 별 모양으로 점 6개를 찍는다
	 * @param trailColor   꼬리 끝 색. 머리 쪽에서 이 색으로 바뀐다
	 * @param trailDensity 꼬리 점 수 (1블록당)
	 * @param trailLife    꼬리 점이 남아 있는 시간 (틱)
	 * @param sparkle      꼬리에 섞여 흩날리는 입자 (density = 1블록당 개수, 소수 가능)
	 * @param burstColor   터질 때 퍼지는 빛 점 색
	 * @param burstPoints  터질 때 빛 점 개수
	 * @param burstRadius  터질 때 퍼지는 거리 (블록)
	 * @param burstParticle 터질 때 같이 뿌리는 입자 (density = 개수)
	 * @param hitSound     대상이나 벽에 맞았을 때 소리
	 */
	public record Effects(SoundFx launchSound, int headColor, double headSize, int trailColor, double trailDensity,
			int trailLife, ParticleFx sparkle, int burstColor, int burstPoints, double burstRadius,
			ParticleFx burstParticle, SoundFx hitSound) {
		/**
		 * 파티클 모습 없이 소리만 내는 투사체 (모습은 클라이언트가 따로 그리는 경우, 예: 코이시 밧줄).
		 * 머리, 꼬리, 터지는 빛을 그리지 않는다.
		 */
		public static Effects soundOnly(SoundFx launchSound, SoundFx hitSound) {
			return new Effects(launchSound, 0xFFFFFF, -1.0, 0xFFFFFF, 0.0, 1, ParticleFx.NONE, 0xFFFFFF, 0, 0.0,
					ParticleFx.NONE, hitSound);
		}

		/** 머리를 그리지 않는지 ({@link #soundOnly}). */
		boolean hidesHead() {
			return headSize < 0.0;
		}
	}

	/**
	 * 투사체가 맞거나 사라질 때 스킬이 할 일 (데미지 외에 기절, 끌어당기기 등). 모든 메서드는 서버 틱에서 불린다.
	 */
	public interface Listener {
		/** 대상에게 맞았을 때 (데미지를 준 직후). hitPos = 맞은 지점. */
		default void onHit(LivingEntity target, Vec3 hitPos) {
		}

		/** 아무도 맞히지 못하고 사라졌을 때 (벽에 맞음, 사거리 끝). */
		default void onExpire(Vec3 pos) {
		}

		/** 매 틱 날아간 뒤 지금 위치 (아직 날아가는 중일 때만). */
		default void onMove(Vec3 pos) {
		}
	}

	private static final Listener NO_LISTENER = new Listener() {
	};

	/** 발사 지점에서 이 거리 안에는 꼬리를 그리지 않는다 (쏘는 사람 시야를 가리지 않게). */
	private static final double TRAIL_START_DISTANCE = 1.0;
	/** 터지는 빛 점의 수명 (틱). */
	private static final int BURST_LIFE = 6;

	private Projectiles() {
	}

	/**
	 * 투사체를 쏜다. 쏜 틱에 바로 첫 구간을 이동하고 판정한다 (가까운 대상도 바로 맞는다).
	 *
	 * @param origin    출발 위치 (투사체 판정 상자의 중심)
	 * @param direction 날아갈 방향 (정규화하지 않아도 된다)
	 * @param damage    대상 하나에게 주는 데미지
	 */
	public static void launch(SkillContext context, Vec3 origin, Vec3 direction, ProjectileSpec spec, float damage,
			Effects effects) {
		launch(context, origin, direction, spec, damage, effects, NO_LISTENER);
	}

	/** 투사체를 쏜다. 맞거나 사라질 때 listener에게 알린다 ({@link Listener}). */
	public static void launch(SkillContext context, Vec3 origin, Vec3 direction, ProjectileSpec spec, float damage,
			Effects effects, Listener listener) {
		effects.launchSound().play(context.level(), origin);
		Flight flight = new Flight(context, origin, direction.normalize(), spec, damage, effects, listener);
		if (!flight.step()) {
			SkillTasks.add(flight);
		}
	}

	/** 이동 구간에 닿은 대상 하나와 출발점에서 닿은 지점까지의 거리. */
	public record Hit(LivingEntity target, double distance) {
	}

	/**
	 * from → end 구간을 지나는 상자(반 크기 hx, hy, hz)에 닿는 대상들 (가까운 순). 각 대상의 히트박스를 상자 반 크기만큼
	 * 키운 뒤 구간이 그 상자를 지나는지 본다. 시전자와 맞힐 수 없는 대상({@link SkillTargets#isValidTarget})은 빠진다.
	 * 투사체, 총알({@code skill.gun}) 등 빠르게 움직이는 판정이 같이 쓴다. 벽 검사는 하지 않는다 (부르는 쪽이 end를 벽 앞으로).
	 */
	public static List<Hit> sweep(ServerLevel level, Entity shooter, Vec3 from, Vec3 end, double hx, double hy,
			double hz) {
		AABB broad = new AABB(from, end).inflate(hx, hy, hz);
		List<Hit> hits = new ArrayList<>();
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, broad,
				e -> SkillTargets.isValidTarget(e, shooter))) {
			AABB box = e.getBoundingBox().inflate(hx, hy, hz);
			if (box.contains(from)) {
				hits.add(new Hit(e, 0.0));
				continue;
			}
			Optional<Vec3> entry = box.clip(from, end);
			entry.ifPresent(point -> hits.add(new Hit(e, from.distanceTo(point))));
		}
		hits.sort(Comparator.comparingDouble(Hit::distance));
		return hits;
	}

	/** 날아가는 투사체 하나. */
	private static final class Flight implements SkillTasks.Task {
		private final SkillContext context;
		private final ServerLevel level;
		private final Vec3 origin;
		private final Vec3 direction;
		private final ProjectileSpec spec;
		private final float damage;
		private final Effects effects;
		private final Listener listener;
		private final double stepPerTick;
		private final Set<UUID> alreadyHit = new HashSet<>();
		private Vec3 position;
		private double traveled;
		private boolean hitAny;

		Flight(SkillContext context, Vec3 origin, Vec3 direction, ProjectileSpec spec, float damage, Effects effects,
				Listener listener) {
			this.listener = listener;
			this.context = context;
			this.level = context.level();
			this.origin = origin;
			this.direction = direction;
			this.spec = spec;
			this.damage = damage;
			this.effects = effects;
			this.stepPerTick = spec.speed() / Ticks.PER_SECOND;
			this.position = origin;
		}

		@Override
		public boolean tick(MinecraftServer server) {
			return step();
		}

		/** 한 틱만큼 이동하며 지나간 구간 전체를 검사한다. @return 투사체가 사라졌으면 true */
		boolean step() {
			double step = Math.min(stepPerTick, spec.range() - traveled);
			Vec3 from = position;
			Vec3 to = from.add(direction.scale(step));

			// 1) 벽: 중심이 지나간 선이 블록에 막히면 그 지점까지만 간다.
			BlockHitResult block = KeystonePillars.clip(level, new ClipContext(from, to, ClipContext.Block.COLLIDER,
					ClipContext.Fluid.NONE, context.player()));
			boolean hitWall = block.getType() == HitResult.Type.BLOCK;
			Vec3 end = hitWall ? block.getLocation() : to;
			// 방패에 막히면 벽에 맞은 것처럼 거기서 사라진다
			Vec3 shielded = ProjectileShields.firstHit(level, context.player(), from, end,
					Math.max(spec.width(), spec.height()) / 2.0);
			if (shielded != null) {
				end = shielded;
				hitWall = true;
			}

			// 2) 대상: 벽 앞까지의 구간에서 닿은 대상을 가까운 순서로.
			for (Hit hit : sweepTargets(from, end)) {
				if (shielded != null && ProjectileShields.behindShield(level, context.player(), hit.target(), shielded)) {
					continue;
				}
				if (!alreadyHit.add(hit.target().getUUID())) {
					continue;
				}
				SkillTargets.hurt(context, hit.target(), damage);
				hitAny = true;
				Vec3 hitPos = from.add(direction.scale(hit.distance()));
				if (spec.stopOnHit()) {
					drawTrail(from, hitPos);
					burst(hitPos);
					listener.onHit(hit.target(), hitPos);
					return true;
				}
				burst(hitPos);
				listener.onHit(hit.target(), hitPos);
			}

			drawTrail(from, end);
			if (hitWall) {
				burst(end);
				if (!hitAny) {
					listener.onExpire(end);
				}
				return true;
			}
			position = end;
			traveled += step;
			boolean done = traveled >= spec.range() - 1.0E-6;
			if (done && !hitAny) {
				listener.onExpire(end);
			} else if (!done) {
				listener.onMove(end);
			}
			return done;
		}

		/** from → end 구간을 지나는 투사체 상자에 닿는 대상들 (가까운 순). */
		private List<Hit> sweepTargets(Vec3 from, Vec3 end) {
			return sweep(level, context.player(), from, end, spec.width() / 2.0, spec.height() / 2.0,
					spec.depth() / 2.0);
		}

		/** 이번 틱에 지나간 구간에 꼬리를 남기고, 끝에 머리를 그린다. */
		private void drawTrail(Vec3 from, Vec3 to) {
			RandomSource random = level.getRandom();
			double length = from.distanceTo(to);
			int count = (int) Math.ceil(length * effects.trailDensity());
			for (int i = 0; i < count; i++) {
				double t = (i + random.nextDouble()) / count;
				Vec3 pos = from.lerp(to, t);
				if (pos.distanceTo(origin) < TRAIL_START_DISTANCE) {
					continue;
				}
				Vec3 jitter = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).scale(0.06);
				// 구간 앞쪽(머리 쪽)일수록 머리 색에 가깝다.
				int color = FxShapes.lerpColor(effects.trailColor(), effects.headColor(), t);
				FxShapes.glow(level, pos.add(jitter), pos.add(jitter), color, effects.trailLife(), true);
			}
			if (!effects.sparkle().isNone()) {
				double expected = length * effects.sparkle().density();
				int sparkles = (int) expected + (random.nextDouble() < expected - (int) expected ? 1 : 0);
				for (int i = 0; i < sparkles; i++) {
					Vec3 pos = from.lerp(to, random.nextDouble());
					if (pos.distanceTo(origin) >= TRAIL_START_DISTANCE) {
						FxShapes.point(level, effects.sparkle(), pos);
					}
				}
			}
			if (!effects.hidesHead() && to.distanceTo(origin) >= TRAIL_START_DISTANCE) {
				drawHead(to);
			}
		}

		/** 머리: 진행 방향에 수직인 평면에 별처럼 퍼진 점 6개 (가운데 + 다섯 꼭짓점). */
		private void drawHead(Vec3 center) {
			Vec3[] basis = FxShapes.perpendicularBasis(direction);
			FxShapes.glow(level, center, center, effects.headColor(), 2, true);
			for (int i = 0; i < 5; i++) {
				double angle = Math.PI * 2.0 * i / 5.0;
				Vec3 pos = center.add(basis[0].scale(Math.sin(angle) * effects.headSize()))
						.add(basis[1].scale(Math.cos(angle) * effects.headSize()));
				FxShapes.glow(level, pos, pos, effects.headColor(), 2, true);
			}
		}

		/** 맞은 자리에서 작게 터진다. */
		private void burst(Vec3 pos) {
			RandomSource random = level.getRandom();
			for (int i = 0; i < effects.burstPoints(); i++) {
				Vec3 dir = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
				Vec3 to = pos.add(dir.scale(effects.burstRadius() * (0.5 + 0.5 * random.nextDouble())));
				FxShapes.glow(level, pos, to, effects.burstColor(), BURST_LIFE, true);
			}
			ParticleFx extra = effects.burstParticle();
			if (!extra.isNone()) {
				UltimateFx.particles(level, extra.particle(), true, pos.x, pos.y, pos.z,
						(int) Math.ceil(extra.density()), 0.15, 0.15, 0.15, 0.12);
			}
			effects.hitSound().play(level, pos);
		}
	}
}

package com.touhoumod.skill;

import com.touhoumod.effect.Dazes;
import com.touhoumod.effect.MotionGuard;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.network.RopeFxPayload;
import com.touhoumod.respawn.DeathCleanup;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.RopeVisual;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.util.Ticks;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 밧줄 던져 끌어당기기 (일반 스킬, 코이시 "캐치 앤드 로즈").
 *
 * <ul>
 *   <li>바라보는 방향으로 밧줄 투사체를 던진다 (공통 투사체 {@link Projectiles}, 모습은 클라이언트가 그림 {@link RopeVisual}).
 *       벽에 맞거나 사거리를 넘으면 사라진다.</li>
 *   <li>처음 맞은 상대 한 명에게 스킬 데미지를 주고 기절시킨 뒤, 시전자 앞 {@code frontGap}블록 위치까지 끌어당긴다
 *       (지형을 따라 이동, 공중이면 떨어짐). 끌려오는 동안 기절이 유지되고, 도착하거나 벽에 막히면 그 자리에서 기절이 풀린다.</li>
 *   <li>시전자가 죽거나 다른 차원으로 가면 끌기가 끝나고 기절이 풀린다. 시전자가 CC에 걸려도 끌기는 계속된다.</li>
 *   <li>CC, 강제 이동 공통 규칙: 끌기 시작할 때 {@link MotionGuard#life}를 기억하고, 옮기기 전마다
 *       {@link MotionGuard#stillSameLife}를 확인한다. 끌려가던 대상이 죽으면 {@link DeathCleanup#EVENT}로 바로 목록에서 뺀다.</li>
 * </ul>
 * 확인: {@code /touhou cctest rose_pull} (끌려가는 도중 죽어서 부활 포인트로 가는지).
 */
public final class RopePullSkill implements Skill {
	/**
	 * 이펙트 설정.
	 *
	 * @param rope        밧줄과 밧줄 끝의 눈 (클라이언트가 그림)
	 * @param throwSound  던지는 소리
	 * @param hitSound    맞는 순간 휘감기는 소리
	 * @param wallSound   벽에 맞아 사라지는 소리
	 */
	public record Effects(RopeVisual rope, SoundFx throwSound, SoundLayers hitSound, SoundFx wallSound) {
	}

	/** 끌어당기기가 이보다 오래 걸리면 (계속 쫓아가는 등) 그 자리에서 끝낸다 (초). */
	private static final double MAX_PULL_SECONDS = 4.0;
	private static final double EPSILON = 1.0E-4;
	private static final double GRAVITY = 0.08;
	private static final double DRAG = 0.98;

	/** 진행 중인 끌어당기기. */
	private static final List<Pull> PULLS = new ArrayList<>();

	private final ProjectileSpec spec;
	private final double pullSpeed;
	private final double frontGap;
	private final Effects fx;

	/**
	 * @param spec      밧줄 투사체 (속도, 사거리, 판정 크기, 첫 대상에서 멈춤)
	 * @param pullSpeed 끌어당기는 속도 (초당 블록)
	 * @param frontGap  끌려온 대상이 멈추는 자리: 시전자 앞 이만큼 (블록)
	 */
	public RopePullSkill(ProjectileSpec spec, double pullSpeed, double frontGap, Effects fx) {
		this.spec = spec;
		this.pullSpeed = pullSpeed;
		this.frontGap = frontGap;
		this.fx = fx;
		FxVisual.register(fx.rope());
	}

	public static void register() {
		DeathCleanup.EVENT.register(RopePullSkill::onDeath);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> PULLS.clear());
	}

	/** 죽은 대상은 끌기에서 빼고, 죽은 시전자의 끌기는 끝낸다 (대상 기절도 풀림). */
	private static void onDeath(LivingEntity entity) {
		for (Pull pull : List.copyOf(PULLS)) {
			if (pull.target == entity) {
				pull.finish(false); // 죽은 대상은 사망 정리가 효과를 모두 지우므로 기절을 따로 풀지 않는다
			} else if (pull.caster == entity) {
				pull.finish(true);
			}
		}
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		ServerLevel level = context.level();
		Vec3 origin = player.getEyePosition().add(0.0, -0.25, 0.0);
		Vec3 direction = player.getLookAngle().normalize();
		int castId = ModNetworking.nextCastId();
		float stepPerTick = (float) (spec.speed() / Ticks.PER_SECOND);
		ModNetworking.sendAround(level, origin, new RopeFxPayload(castId, RopeFxPayload.LAUNCH, player.getId(), -1,
				fx.rope().id(), origin, direction, stepPerTick, (float) spec.range()));
		Projectiles.launch(context, origin, direction, spec, context.skillDamage(),
				Projectiles.Effects.soundOnly(fx.throwSound(), SoundFx.NONE), new Projectiles.Listener() {
					@Override
					public void onHit(LivingEntity target, Vec3 hitPos) {
						fx.hitSound().play(level, hitPos);
						if (!MotionGuard.canCrowdControl(target) || !player.isAlive() || player.level() != level) {
							sendEnd(level, castId, player.getId(), hitPos); // 맞고 죽었거나 시전자가 없음: 끌지 않는다
							return;
						}
						ModNetworking.sendAround(level, hitPos, new RopeFxPayload(castId, RopeFxPayload.ATTACH,
								player.getId(), target.getId(), fx.rope().id(), hitPos, direction, 0f, 0f));
						startPull(level, castId, player, target, () -> slotFor(player, target));
					}

					@Override
					public void onExpire(Vec3 pos) {
						fx.wallSound().play(level, pos);
						sendEnd(level, castId, player.getId(), pos);
					}
				});
		return true;
	}

	/** 시전자 앞 frontGap 자리 (발 위치, 시전자와 같은 높이). 두 몸이 겹치지 않게 최소한 몸 두께만큼은 띄운다. */
	private Vec3 slotFor(ServerPlayer caster, LivingEntity target) {
		Vec3 look = caster.getLookAngle();
		Vec3 forward = new Vec3(look.x, 0.0, look.z);
		if (forward.lengthSqr() < 1.0E-6) {
			float yaw = caster.getYRot() * Mth.DEG_TO_RAD;
			forward = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
		}
		double gap = Math.max(frontGap, caster.getBbWidth() * 0.5 + target.getBbWidth() * 0.5 + 0.05);
		return caster.position().add(forward.normalize().scale(gap));
	}

	private void startPull(ServerLevel level, int castId, ServerPlayer caster, LivingEntity target,
			Supplier<Vec3> slot) {
		Dazes.apply(target, MAX_PULL_SECONDS + 1.0); // 끌려오는 동안 기절 (끝나면 바로 푼다)
		if (!Dazes.isDazed(target)) {
			sendEnd(level, castId, caster == null ? -1 : caster.getId(), target.position());
			return;
		}
		Pull pull = new Pull(level, castId, caster, target, slot, pullSpeed / Ticks.PER_SECOND);
		PULLS.add(pull);
		SkillTasks.add(pull);
	}

	/**
	 * CC 사망 테스트용: player를 자기 앞 distance블록 지점으로 끌어당기기 시작한다 (시전자 없이, 기절 포함).
	 * {@code /touhou cctest rose_pull}이 끌려가는 도중 죽여서 부활 포인트로 가는지 본다.
	 */
	public void startTestPull(ServerPlayer player, double distance) {
		Vec3 look = player.getLookAngle();
		Vec3 forward = new Vec3(look.x, 0.0, look.z);
		forward = forward.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : forward.normalize();
		Vec3 anchor = player.position().add(forward.scale(distance));
		startPull(player.level(), ModNetworking.nextCastId(), null, player, () -> anchor);
	}

	private void sendEnd(ServerLevel level, int castId, int casterId, Vec3 pos) {
		ModNetworking.sendAround(level, pos, new RopeFxPayload(castId, RopeFxPayload.END, casterId, -1,
				fx.rope().id(), pos, Vec3.ZERO, 0f, 0f));
	}

	/** 끌려오는 대상 하나. */
	private final class Pull implements SkillTasks.Task {
		final ServerLevel level;
		final int castId;
		/** 시전자 (CC 테스트에서는 null: 고정 지점으로 끈다). */
		final ServerPlayer caster;
		final LivingEntity target;
		final Supplier<Vec3> slot;
		final double stepPerTick;
		/** 끌기 시작할 때 대상의 생명 번호 (그 사이 부활했으면 옮기지 않는다). */
		final int life;
		Vec3 position;
		double fallSpeed;
		int age;
		boolean done;

		Pull(ServerLevel level, int castId, ServerPlayer caster, LivingEntity target, Supplier<Vec3> slot,
				double stepPerTick) {
			this.level = level;
			this.castId = castId;
			this.caster = caster;
			this.target = target;
			this.slot = slot;
			this.stepPerTick = stepPerTick;
			this.life = MotionGuard.life(target);
			this.position = target.position();
		}

		@Override
		public boolean tick(MinecraftServer server) {
			if (done) {
				return true;
			}
			age++;
			// 죽었거나 그 사이 부활한 대상은 건드리지 않고 버린다 (공통 검사)
			if (!MotionGuard.stillSameLife(target, life) || target.level() != level) {
				finish(false);
				return true;
			}
			if (caster != null && (!caster.isAlive() || caster.isRemoved() || caster.level() != level)) {
				finish(true);
				return true;
			}
			if (age > Ticks.fromSeconds(MAX_PULL_SECONDS)) {
				finish(true);
				return true;
			}
			Vec3 goal = slot.get();
			Vec3 toGoal = new Vec3(goal.x - position.x, 0.0, goal.z - position.z);
			double distance = toGoal.length();
			if (distance <= EPSILON) {
				finish(true); // 도착
				return true;
			}
			Vec3 direction = toGoal.scale(1.0 / distance);
			double want = Math.min(stepPerTick, distance);
			DashManager.Move step = DashManager.move(target, position, direction, want, true, null);
			Vec3 pos = step.position();
			// 수직: 발밑이 비었으면 떨어진다
			double drop = DashManager.freeDrop(target, pos, 4.0);
			if (drop > EPSILON) {
				fallSpeed = (fallSpeed + GRAVITY) * DRAG;
				pos = pos.add(0.0, -Math.min(fallSpeed, drop), 0.0);
			} else {
				fallSpeed = 0.0;
			}
			position = pos;
			boolean blocked = step.moved() + EPSILON < want;
			boolean arrived = !blocked && distance - want <= EPSILON;
			place(blocked || arrived ? Vec3.ZERO : direction.scale(stepPerTick));
			if (blocked || arrived) {
				finish(true); // 벽에 막히면 그 자리에서, 도착하면 앞에서 기절이 풀린다
				return true;
			}
			return false;
		}

		private void place(Vec3 velocity) {
			if (target instanceof ServerPlayer p) {
				p.connection.teleport(new PositionMoveRotation(position, velocity, 0.0f, 0.0f), Relative.ROTATION);
			} else {
				target.setPos(position);
				target.setDeltaMovement(Vec3.ZERO);
			}
			target.resetFallDistance();
			target.needsSync = true;
		}

		/** 끌기를 끝낸다. releaseDaze면 끌기 기절을 푼다 (죽은 대상은 사망 정리가 지우므로 false). */
		void finish(boolean releaseDaze) {
			if (done) {
				return;
			}
			done = true;
			PULLS.remove(this);
			if (releaseDaze && target.isAlive()) {
				Dazes.release(target);
			}
			sendEnd(level, castId, caster == null ? -1 : caster.getId(), target.position());
		}
	}
}

package com.touhoumod.skill;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.skill.fx.BeamFx;
import com.touhoumod.skill.fx.FxShapes;
import com.touhoumod.skill.fx.MagicCircleFx;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.util.Ticks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * 원기둥 레이저: 시전(마법진 충전, 사용자 고정됨 + 스킬 봉인) → 마법진에서 레이저 발사.
 *
 * <ul>
 *   <li>1단계: 사용한 순간 바라보는 방향(위아래 포함)을 고정한다. 눈 위치에서 gap만큼 앞에 그 방향을 정면으로
 *       마주 보는 원형 마법진이 시전 시간 동안 점점 완성된다. 데미지 없음.</li>
 *   <li>2단계: 마법진 중심에서 고정된 방향으로 원기둥 범위 안의 대상에게 발사 순간 한 번 데미지.
 *       블록을 뚫고 지나가고, 같은 대상은 한 번만 맞으며, 나 자신은 제외.</li>
 * </ul>
 * 판정은 서버가 원기둥으로 하고({@link SkillTargets#inCylinder}), 파티클은 보이기만 한다.
 * 시전 중 사용자가 죽거나 나가면 취소된다.
 */
public class BeamSkill implements Skill {
	/**
	 * 레이저 판정 크기와 시간 설정.
	 *
	 * @param chargeSeconds  시전 시간(초). 이 동안 사용자는 고정됨 + 스킬 봉인, 마법진이 그려진다
	 * @param gap            눈 위치에서 마법진(레이저 시작면)까지의 거리 (블록)
	 * @param diameter       원기둥 지름 (마법진 지름과 같다)
	 * @param length         원기둥 길이 (블록)
	 * @param visibleSeconds 레이저 모습이 보이는 시간(초). 판정과는 관계없다
	 */
	public record Shape(double chargeSeconds, double gap, double diameter, double length, double visibleSeconds) {
		double radius() {
			return diameter / 2.0;
		}
	}

	/**
	 * 레이저 이펙트 설정.
	 *
	 * @param circle      시전 중 그려지는 마법진
	 * @param beam        발사된 레이저 모습
	 * @param charge      시전 중 마법진 중심으로 모여드는 입자 (density = 틱당 개수, 소수 가능)
	 * @param chargeSound 시전 시작 (충전) 소리
	 * @param fireSound   발사 소리
	 */
	public record Effects(MagicCircleFx circle, BeamFx beam, ParticleFx charge, SoundFx chargeSound,
			SoundFx fireSound) {
	}

	private final Shape shape;
	private final Effects effects;

	public BeamSkill(Shape shape, Effects effects) {
		this.shape = shape;
		this.effects = effects;
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		DashManager.stop(player);

		Vec3 direction = player.getLookAngle().normalize();
		Vec3 center = player.getEyePosition().add(direction.scale(shape.gap()));

		ModEffects.apply(player, ModEffects.ROOTED, shape.chargeSeconds());
		ModEffects.apply(player, ModEffects.SKILL_LOCK, shape.chargeSeconds());
		effects.chargeSound().play(context.level(), center);

		BeamTask task = new BeamTask(context, player.getUUID(), direction, center);
		if (!task.tick(context.level().getServer())) { // 사용한 바로 그 틱부터 마법진이 보이게
			SkillTasks.add(task);
		}
		return true;
	}

	private final class BeamTask implements SkillTasks.Task {
		private final SkillContext context;
		private final UUID ownerId;
		private final ServerLevel level;
		private final Vec3 direction;
		/** 마법진 중심 = 레이저 시작면 중심 */
		private final Vec3 center;
		private final int chargeTicks;
		private int age;

		BeamTask(SkillContext context, UUID ownerId, Vec3 direction, Vec3 center) {
			this.context = context;
			this.ownerId = ownerId;
			this.level = context.level();
			this.direction = direction;
			this.center = center;
			this.chargeTicks = Ticks.fromSecondsAtLeastOne(shape.chargeSeconds());
		}

		@Override
		public boolean tick(MinecraftServer server) {
			ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);
			if (owner == null || !owner.isAlive() || owner.level() != level) {
				return true; // 사용자가 죽거나 나가면 취소 (그려진 마법진은 수명이 끝나면 사라짐)
			}
			if (age < chargeTicks) {
				chargeTick();
				age++;
				return false;
			}
			fire();
			return true;
		}

		/** 1단계: 이번 틱에 새로 드러난 마법진 부분만 보낸다. 수명은 발사 순간까지. */
		private void chargeTick() {
			double revealFrom = age == 0 ? -1.0 : age / (double) chargeTicks;
			double revealTo = (age + 1) / (double) chargeTicks;
			effects.circle().draw(level, center, direction, revealFrom, revealTo, chargeTicks - age);
			spawnCharge();
		}

		/** 마법진 둘레 바깥에서 중심으로 빨려 들어오는 입자. */
		private void spawnCharge() {
			ParticleFx fx = effects.charge();
			if (fx.isNone()) {
				return;
			}
			RandomSource random = level.getRandom();
			int count = (int) fx.density() + (random.nextDouble() < fx.density() - (int) fx.density() ? 1 : 0);
			Vec3[] basis = FxShapes.perpendicularBasis(direction);
			for (int i = 0; i < count; i++) {
				double angle = random.nextDouble() * Math.PI * 2.0;
				double r = shape.radius() * (1.1 + random.nextDouble() * 0.4);
				Vec3 start = center.add(basis[0].scale(Math.cos(angle) * r)).add(basis[1].scale(Math.sin(angle) * r))
						.add(direction.scale((random.nextDouble() - 0.5) * 1.5));
				FxShapes.moving(level, fx, start, center.subtract(start).scale(1.0 / 12.0));
			}
		}

		/** 2단계: 발사. 원기둥 안의 대상에게 한 번씩 데미지, 레이저 모습을 정해진 시간 동안 보여 준다. */
		private void fire() {
			effects.fireSound().play(level, center);
			effects.beam().draw(level, center, direction, shape.radius(), shape.length(),
					Ticks.fromSecondsAtLeastOne(shape.visibleSeconds()));

			float damage = context.skillDamage();
			for (LivingEntity target : SkillTargets.inCylinder(level, context.player(), center, direction,
					shape.radius(), shape.length())) {
				SkillTargets.hurt(context, target, damage);
			}
		}
	}
}

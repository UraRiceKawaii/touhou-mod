package com.touhoumod.skill;

import com.touhoumod.respawn.Respawns;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.network.BeamCastPayload;
import com.touhoumod.network.FxCancelPayload;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.skill.fx.BeamVisual;
import com.touhoumod.skill.fx.Cutscene;
import com.touhoumod.skill.fx.Cutscenes;
import com.touhoumod.skill.fx.FxShapes;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.shield.ProjectileShields;
import com.touhoumod.skill.shield.ShieldCut;
import com.touhoumod.util.Ticks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * 원기둥 빔: 시전(마법진 충전, 사용자 고정됨 + 스킬 봉인) → 마법진에서 빔 발사.
 *
 * <ul>
 *   <li>1단계: 사용한 순간 바라보는 방향(위아래 포함)을 고정한다. 눈 위치에서 circleGap만큼 앞에 그 방향을 정면으로
 *       마주 보는 마법진이 생긴다. 데미지 없음.</li>
 *   <li>2단계: 고정된 방향으로 원기둥 범위 안의 대상에게 발사 순간 한 번 데미지.
 *       블록을 뚫고 지나가고, 같은 대상은 한 번만 맞으며, 나 자신은 제외.</li>
 * </ul>
 *
 * <p>판정과 모습은 따로 정한다. 판정 원기둥은 눈 위치에서 hitGap만큼 앞에서 시작해 length만큼 뻗고,
 * 빔 모습은 마법진(circleGap)에서 시작해 판정과 같은 지점에서 끝난다.
 * 모습은 클라이언트가 직접 그린다: 서버는 시전 시작 때 주변 플레이어에게 작은 패킷({@link BeamCastPayload}) 하나만 보내고,
 * 모습 설정은 {@link BeamVisual}에 있다. 시전 중 사용자가 죽거나 나가면 취소 패킷을 보내 마법진을 지운다.
 */
public class BeamSkill implements Skill {
	/**
	 * 빔 판정 크기와 시간 설정.
	 *
	 * @param chargeSeconds  시전 시간(초). 이 동안 사용자는 고정됨 + 스킬 봉인, 마법진이 그려진다
	 * @param hitGap         눈 위치에서 판정 원기둥 시작면까지의 거리 (블록)
	 * @param circleGap      눈 위치에서 마법진(빔 모습 시작면)까지의 거리 (블록)
	 * @param diameter       원기둥 지름 (모습도 이 굵기로 그려진다)
	 * @param length         판정 원기둥 길이 (블록). 빔 모습은 판정과 같은 지점에서 끝난다
	 * @param visibleSeconds 빔 모습이 보이는 시간(초, 줄어들며 사라지는 시간 포함). 판정과는 관계없다
	 */
	public record Shape(double chargeSeconds, double hitGap, double circleGap, double diameter, double length,
			double visibleSeconds) {
		double radius() {
			return diameter / 2.0;
		}

		/** 빔 모습 길이 = 판정 끝 지점까지. */
		double visualLength() {
			return Math.max(0.0, hitGap + length - circleGap);
		}
	}

	/**
	 * 빔 이펙트 설정.
	 *
	 * @param visual      클라이언트가 그리는 빔과 마법진 모습
	 * @param charge      시전 중 마법진 중심으로 모여드는 입자 (density = 틱당 개수, 소수 가능). 서버가 파티클로 보낸다
	 * @param chargeSound 시전 시작 (충전) 소리
	 * @param fireSound   발사 소리
	 */
	public record Effects(BeamVisual visual, ParticleFx charge, SoundFx chargeSound, SoundFx fireSound) {
	}

	private final Shape shape;
	private final Effects effects;
	/** 시전자 화면 카메라 연출 (없으면 null). */
	private Cutscene cutscene;

	public BeamSkill(Shape shape, Effects effects) {
		this.shape = shape;
		this.effects = effects;
		FxVisual.register(effects.visual());
	}

	/** 시전 시간 동안 시전자 화면에서만 보이는 카메라 연출을 붙인다. */
	public BeamSkill cutscene(Cutscene cutscene) {
		FxVisual.register(cutscene);
		this.cutscene = cutscene;
		return this;
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(shape.chargeSeconds());
		description.damage();
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		DashManager.stop(player);

		Vec3 direction = player.getLookAngle().normalize();
		Vec3 eye = player.getEyePosition();
		Vec3 hitStart = eye.add(direction.scale(shape.hitGap()));
		Vec3 circleCenter = eye.add(direction.scale(shape.circleGap()));

		ModEffects.apply(player, ModEffects.ROOTED, shape.chargeSeconds());
		ModEffects.apply(player, ModEffects.SKILL_LOCK, shape.chargeSeconds());
		effects.chargeSound().play(context.level(), circleCenter);

		BeamTask task = new BeamTask(context, player.getUUID(), direction, hitStart, circleCenter);
		ModNetworking.sendAround(context.level(), circleCenter, new BeamCastPayload(task.castId, player.getId(),
				effects.visual().id(), circleCenter, direction, (float) shape.radius(), (float) shape.visualLength(),
				task.chargeTicks, Ticks.fromSecondsAtLeastOne(shape.visibleSeconds())));
		Cutscenes.play(context, cutscene, task.castId, task.chargeTicks, direction);
		if (!task.tick(context.level().getServer())) { // 사용한 바로 그 틱부터 시작
			SkillTasks.add(task);
		}
		return true;
	}

	private final class BeamTask implements SkillTasks.Task {
		private final int castId = ModNetworking.nextCastId();
		private final SkillContext context;
		private final UUID ownerId;
		/** 시전할 때의 부활 횟수. 시전 중 사용자가 죽었다 즉시 부활하면 달라져서 취소된다. */
		private final int ownerLife;
		private final ServerLevel level;
		private final Vec3 direction;
		/** 판정 원기둥 시작면 중심 */
		private final Vec3 hitStart;
		/** 마법진 중심 (모습, 충전 입자 기준) */
		private final Vec3 circleCenter;
		private final int chargeTicks;
		private int age;

		BeamTask(SkillContext context, UUID ownerId, Vec3 direction, Vec3 hitStart, Vec3 circleCenter) {
			this.context = context;
			this.ownerId = ownerId;
			this.ownerLife = Respawns.life(ownerId);
			this.level = context.level();
			this.direction = direction;
			this.hitStart = hitStart;
			this.circleCenter = circleCenter;
			this.chargeTicks = Ticks.fromSecondsAtLeastOne(shape.chargeSeconds());
		}

		@Override
		public boolean tick(MinecraftServer server) {
			ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);
			if (owner == null || !owner.isAlive() || owner.level() != level || Respawns.life(ownerId) != ownerLife) {
				cancel();
				return true;
			}
			if (age < chargeTicks) {
				spawnCharge();
				age++;
				return false;
			}
			fire();
			return true;
		}

		/** 시전 중 사용자가 죽거나 나가거나 서버가 꺼지면: 클라이언트의 마법진을 지운다. */
		@Override
		public void cancel() {
			ModNetworking.sendAround(level, circleCenter, new FxCancelPayload(castId));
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
				Vec3 start = circleCenter.add(basis[0].scale(Math.cos(angle) * r)).add(basis[1].scale(Math.sin(angle) * r))
						.add(direction.scale((random.nextDouble() - 0.5) * 1.5));
				FxShapes.moving(level, fx, start, circleCenter.subtract(start).scale(1.0 / 12.0));
			}
		}

		/** 2단계: 발사. 판정 원기둥 안의 대상에게 한 번씩 데미지. 빔 모습은 클라이언트가 같은 시점에 그린다. */
		private void fire() {
			effects.fireSound().play(level, circleCenter);
			float damage = context.skillDamage();
			// 방패에 가려진 부분은 이펙트와 판정 모두 사라진다
			List<ShieldCut> cuts = ProjectileShields.cutsFor(level, context.player(), hitStart, direction,
					shape.radius(), shape.length());
			ProjectileShields.sendCuts(level, circleCenter, castId, cuts);
			for (LivingEntity target : SkillTargets.inCylinder(level, context.player(), hitStart, direction,
					shape.radius(), shape.length())) {
				if (SkillTargets.beamReaches(target, hitStart, direction, shape.radius(), shape.length(), cuts)) {
					SkillTargets.hurt(context, target, damage);
				}
			}
		}
	}
}

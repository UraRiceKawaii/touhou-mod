package com.touhoumod.skill;

import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.util.Ticks;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/**
 * 모든 캐릭터가 같이 쓰는 공통 돌진.
 * 방향과 거리는 {@link DashTargeting} 규칙(땅/공중, 시선, 커서가 가리키는 지점)으로 정하고,
 * 이동 중 벽이나 땅에 막히면 그 자리에서 멈춘다. 이동 중에는 중력이 없다.
 * {@link #then(AreaDamageSkill)}으로 도착 지점 효과를 이어 붙일 수 있다.
 */
public class DashSkill implements Skill {
	/** 바닐라 걷기 속도 (초당 블록). 속도 배율 1.0 = 이 속도. */
	public static final double VANILLA_WALK_SPEED = 4.317;
	/** 이보다 짧은 돌진은 발동하지 않는다 (쿨타임도 안 돎). */
	private static final double MIN_DISTANCE = 0.1;

	/** 돌진 이펙트 설정. */
	public record Effects(SoundFx startSound, ParticleFx trail) {
		public static final Effects DEFAULT = new Effects(
				SoundFx.of(SoundEvents.BREEZE_JUMP, 0.8f, 1.2f),
				ParticleFx.of(ParticleTypes.CLOUD, 3.0));
	}

	/** 돌진이 끝난 뒤 이어지는 동작. bodyCenter는 도착 시 몸 중심 위치. */
	@FunctionalInterface
	public interface Followup {
		void run(SkillContext context, Vec3 bodyCenter);
	}

	private final double maxRange;
	private final double speedMultiplier;
	private final DashTargeting.EntityMode entityMode;
	private final Effects effects;
	private final Followup followup;

	/**
	 * @param maxRange        최대 사거리(블록)
	 * @param speedMultiplier 속도 배율 (1.0 = 바닐라 걷기 속도)
	 * @param entityMode      커서가 생명체를 가리킬 때: 앞에서 멈춤 / 통과 / 무시
	 */
	public DashSkill(double maxRange, double speedMultiplier, DashTargeting.EntityMode entityMode) {
		this(maxRange, speedMultiplier, entityMode, Effects.DEFAULT, null);
	}

	public DashSkill(double maxRange, double speedMultiplier, DashTargeting.EntityMode entityMode, Effects effects) {
		this(maxRange, speedMultiplier, entityMode, effects, null);
	}

	private DashSkill(double maxRange, double speedMultiplier, DashTargeting.EntityMode entityMode, Effects effects,
			Followup followup) {
		this.maxRange = maxRange;
		this.speedMultiplier = speedMultiplier;
		this.entityMode = entityMode;
		this.effects = effects;
		this.followup = followup;
	}

	/** 돌진이 끝난 지점(몸 중심)에서 범위 공격을 한다. */
	public DashSkill then(AreaDamageSkill area) {
		return new DashSkill(maxRange, speedMultiplier, entityMode, effects, area::strike);
	}

	/** 돌진이 끝난 뒤 임의의 동작을 실행한다. */
	public DashSkill then(Followup next) {
		return new DashSkill(maxRange, speedMultiplier, entityMode, effects, next);
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		DashTargeting.Plan plan = DashTargeting.plan(player, maxRange, entityMode);
		if (plan.distance() < MIN_DISTANCE) {
			return false;
		}

		double blocksPerTick = VANILLA_WALK_SPEED * speedMultiplier / Ticks.PER_SECOND;
		DashManager.Request request = new DashManager.Request(plan.direction(), plan.distance(), blocksPerTick,
				effects.trail(),
				followup == null ? null : feet -> followup.run(context,
						feet.add(0.0, player.getBbHeight() / 2.0, 0.0)));

		if (!DashManager.start(player, request)) {
			return false; // 바로 앞이 막혀 있으면 발동하지 않음 (쿨타임도 안 돎)
		}
		effects.startSound().play(context.level(), player.position());
		return true;
	}
}

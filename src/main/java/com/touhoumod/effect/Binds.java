package com.touhoumod.effect;

import com.touhoumod.skill.DashManager;
import com.touhoumod.skill.GroundWingSkill;
import com.touhoumod.skill.SkillCasts;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * 속박({@link ModEffects#BOUND}) 걸기. 여러 캐릭터의 스킬이 같이 쓴다.
 *
 * <p>속박 중에는 이동, 점프, 이동 스킬을 쓸 수 없다. 평타, 이동이 아닌 스킬, 궁극기, 시야 회전은 자유롭다.
 * 걸리는 순간 진행 중인 이동 스킬(돌진, 그라운드 윙, 이동 스킬 충전)은 바로 멈춘다. 유지형 스킬은 끊기지 않는다.
 */
public final class Binds {
	private Binds() {
	}

	/** seconds초 동안 속박한다. 이미 속박 중이면 더 긴 쪽으로. */
	public static void apply(LivingEntity target, double seconds) {
		if (!MotionGuard.canCrowdControl(target)) {
			return; // 죽었거나 방금 부활한 대상에게는 걸지 않는다 (그 공격으로 죽어 부활 지점에 있는 플레이어 등)
		}
		if (target instanceof ServerPlayer player) {
			SkillCasts.cancelMovementCharge(player);
			DashManager.stop(player);
			GroundWingSkill.interrupt(player);
		}
		ModEffects.apply(target, ModEffects.BOUND, seconds);
		target.setDeltaMovement(0.0, Math.min(0.0, target.getDeltaMovement().y), 0.0);
		target.needsSync = true;
	}

	public static boolean isBound(LivingEntity target) {
		return target.hasEffect(ModEffects.BOUND);
	}
}

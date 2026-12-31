package com.touhoumod.effect;

import com.touhoumod.skill.SkillCasts;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * 침묵({@link ModEffects#SILENCED}) 걸기. 여러 캐릭터의 스킬이 같이 쓴다.
 *
 * <p>침묵 중에는 스킬과 궁극기를 쓸 수 없다 (SkillItem). 이동, 점프, 평타, 시야 전환은 가능하다.
 * 걸리는 순간 유지 중인 스킬과 충전 중인 스킬이 바로 끊긴다. 이미 진행 중인 돌진 같은 동작은 끊지 않는다.
 */
public final class Silences {
	private Silences() {
	}

	/** seconds초 동안 침묵시킨다. 이미 침묵 중이면 더 긴 쪽으로. */
	public static void apply(LivingEntity target, double seconds) {
		if (!MotionGuard.canCrowdControl(target)) {
			return; // 죽었거나 방금 부활한 대상에게는 걸지 않는다
		}
		if (target instanceof ServerPlayer player) {
			SkillCasts.cancelCharge(player);
			SkillCasts.interruptChannel(player);
		}
		ModEffects.apply(target, ModEffects.SILENCED, seconds);
	}

	public static boolean isSilenced(LivingEntity target) {
		return target.hasEffect(ModEffects.SILENCED);
	}
}

package com.touhoumod.effect;

import com.touhoumod.skill.DashManager;
import com.touhoumod.skill.GroundWingSkill;
import com.touhoumod.skill.GuardSkill;
import com.touhoumod.skill.SkillCasts;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * 행동 불가({@link ModEffects#STUNNED}) 걸기와 풀기. 여러 캐릭터의 스킬이 같이 쓴다.
 *
 * <p>행동 불가 중에는 이동, 점프, 평타, 스킬, 궁극기를 쓸 수 없다. 시야는 돌릴 수 있다.
 * 걸리는 순간 쓰고 있던 충전 스킬의 충전, 돌진, 방어 자세(백루검 등)는 바로 취소된다.
 */
public final class Stuns {
	private Stuns() {
	}

	/** 풀 때까지({@link #release}) 행동 불가를 건다. */
	public static void apply(LivingEntity target) {
		if (!MotionGuard.canCrowdControl(target)) {
			return; // 죽었거나 방금 부활한 대상에게는 걸지 않는다 (그 공격으로 죽어 부활 지점에 있는 플레이어 등)
		}
		if (target instanceof ServerPlayer player) {
			SkillCasts.cancelCharge(player);
			DashManager.stop(player);
			GuardSkill.cancel(player);
			GroundWingSkill.interrupt(player);
			if (player.isUsingItem()) {
				player.stopUsingItem();
			}
		}
		// 진행 중이던 동작을 먼저 끝낸 뒤 건다 (끝내는 쪽이 자기 행동 제한을 풀면서 이 효과를 지우지 않게)
		ModEffects.applyUntilRemoved(target, ModEffects.STUNNED);
	}

	/** 행동 불가를 푼다. */
	public static void release(LivingEntity target) {
		target.removeEffect(ModEffects.STUNNED);
	}

	public static boolean isStunned(LivingEntity target) {
		return target.hasEffect(ModEffects.STUNNED);
	}
}

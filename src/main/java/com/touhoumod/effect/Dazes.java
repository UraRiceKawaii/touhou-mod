package com.touhoumod.effect;

import com.touhoumod.combat.Knockbacks;
import com.touhoumod.skill.DashManager;
import com.touhoumod.skill.GroundWingSkill;
import com.touhoumod.skill.GuardSkill;
import com.touhoumod.skill.PanoramaShotSkill;
import com.touhoumod.skill.SkillCasts;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * 기절({@link ModEffects#DAZED}) 걸기. 여러 캐릭터의 스킬이 같이 쓴다.
 *
 * <p>기절 중에는 이동, 점프, 평타, 스킬, 궁극기를 쓸 수 없고 시야도 돌릴 수 없다.
 * 걸리는 순간 유지형 스킬, 충전 중인 스킬, 돌진, 그라운드 윙, 방어 자세, 카메라 모드(풀 파노라마 샷)가 바로 끊긴다.
 * 머리 위에 별이 돈다 (모두에게 보임, {@link StatusMarkers}).
 * (마리사 그라운드 윙의 "행동 불가" {@link Stuns}와는 다른 효과다.)
 */
public final class Dazes {
	private Dazes() {
	}

	/** seconds초 동안 기절시킨다. 이미 기절 중이면 더 긴 쪽으로. */
	public static void apply(LivingEntity target, double seconds) {
		if (!MotionGuard.canCrowdControl(target)) {
			return; // 죽었거나 방금 부활한 대상에게는 걸지 않는다 (그 공격으로 죽어 부활 지점에 있는 플레이어 등)
		}
		if (target instanceof ServerPlayer player) {
			SkillCasts.cancelCharge(player);
			SkillCasts.interruptChannel(player);
			DashManager.stop(player);
			GuardSkill.cancel(player);
			GroundWingSkill.interrupt(player);
			PanoramaShotSkill.cancelCameraMode(player);
			if (player.isUsingItem()) {
				player.stopUsingItem();
			}
		}
		// 진행 중이던 동작을 먼저 끝낸 뒤 건다 (끝내는 쪽이 자기 행동 제한을 풀면서 이 효과를 지우지 않게)
		ModEffects.apply(target, ModEffects.DAZED, seconds);
		target.setDeltaMovement(0.0, Math.min(0.0, target.getDeltaMovement().y), 0.0);
		target.needsSync = true;
		if (!Knockbacks.justKnocked(target)) { // 평타 넉백과 함께 걸렸으면(방패 타격) 이미 보낸 넉백을 덮지 않는다
			target.syncVelocity = true; // 움직이던 관성을 클라이언트에서도 멈춘다 (스킬 데미지는 속도를 보내지 않는다)
		}
	}

	/** 기절을 바로 푼다 (끌어당기기가 끝났을 때 등). */
	public static void release(LivingEntity target) {
		target.removeEffect(ModEffects.DAZED);
	}

	public static boolean isDazed(LivingEntity target) {
		return target.hasEffect(ModEffects.DAZED);
	}
}

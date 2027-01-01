package com.touhoumod.effect;

import com.touhoumod.skill.PanoramaShotSkill;
import com.touhoumod.skill.SkillCasts;
import com.touhoumod.skill.StalkSkill;
import com.touhoumod.zone.ZoneCapture;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * 다른 것이 플레이어의 위치를 바꿀 때의 공통 규칙: <b>위치를 바꾸는 효과에는 하던 일이 모두 끊긴다</b>
 * (점령 시도, 충전, 유지형 스킬, 카메라 모드). 밀어내기, 띄우기, 끌어당기기, 들어올리기, 밖으로 내보내기 모두.
 *
 * <p>기절, 행동 불가, 띄워짐처럼 CC를 함께 거는 이동은 CC가 걸리는 순간 이미 끊긴다. CC 없이 위치만 바꾸는 코드는
 * 옮기기 직전에 {@link #interrupt}를 부른다. 자기가 쓴 이동 스킬과 평타 넉백은 여기에 들어가지 않는다.
 */
public final class ForcedMoves {
	private ForcedMoves() {
	}

	/** 위치가 바뀌는 대상이 하던 일을 끊는다. 플레이어가 아니면 아무 일도 없다. */
	public static void interrupt(LivingEntity target) {
		if (target instanceof ServerPlayer player) {
			ZoneCapture.interrupt(player);
			SkillCasts.cancelCharge(player);
			SkillCasts.interruptChannel(player);
			PanoramaShotSkill.cancelCameraMode(player);
			StalkSkill.interrupt(player);
		}
	}

	/**
	 * 살짝 띄우며 밀어낸다: direction(수평)으로 distance블록 미끄러지고, rise(틱당 블록)의 속도로 떠오른다.
	 * 속도만 한 번 주므로 벽에는 자연스럽게 막히고, 죽은 뒤까지 남는 것이 없다. 면역이거나 고정된 대상은 밀리지 않는다.
	 */
	public static boolean push(LivingEntity target, Vec3 direction, double distance, double rise) {
		Vec3 flat = direction.multiply(1.0, 0.0, 1.0);
		if (!MotionGuard.canCrowdControl(target) || target.hasEffect(ModEffects.ROOTED)
				|| target.hasEffect(ModEffects.PHOTO_FREEZE) || target.hasEffect(ModEffects.REVIVING)
				|| target.isPassenger() || flat.lengthSqr() < 1.0E-8) {
			return false;
		}
		double resistance = target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
		if (resistance >= 1.0) {
			return false;
		}
		interrupt(target);
		double up = Math.max(rise, target.getDeltaMovement().y);
		Vec3 speed = flat.normalize().scale(distance * (1.0 - resistance) / slideDistance(up, target.onGround()));
		target.setDeltaMovement(speed.x, up, speed.z);
		target.needsSync = true;
		target.syncVelocity = true; // 플레이어의 움직임은 클라이언트가 계산하므로 속도를 보내 준다
		return true;
	}

	/** 수평 속도 1로 밀렸을 때 미끄러져 가는 거리 (블록): 공중에서는 바닐라 공기 저항, 땅에서는 보통 블록의 마찰. */
	public static double slideDistance(double rise, boolean onGround) {
		double distance = 0.0;
		double speed = 1.0;
		double height = 0.0;
		double vertical = rise;
		boolean ground = onGround; // 땅에서 밀려 떠오르는 첫 틱에도 땅의 마찰이 적용된다 (바닐라)
		for (int i = 0; i < 40; i++) {
			distance += speed;
			height = Math.max(0.0, height + vertical);
			speed *= ground ? 0.6 * 0.91 : 0.91;
			ground = height <= 0.0;
			vertical = ground ? 0.0 : (vertical - 0.08) * 0.98;
		}
		return distance;
	}
}

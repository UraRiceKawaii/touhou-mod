package com.touhoumod.effect;

import com.touhoumod.TouhouMod;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.HashSet;
import java.util.Set;

/**
 * 무의식의 시선({@link ModEffects#UNCONSCIOUS_GAZE}, 코이시 궁극기) 걸기.
 *
 * <ul>
 *   <li>걷기 이동 속도 ×{@link ModEffects#GAZED_SPEED_MULTIPLIER} (효과 자체의 속성 수정자).</li>
 *   <li>공격 속도는 캐릭터와 상관없이 정확히 {@link #ATTACK_SPEED}: 캐릭터마다 공격 속도가 달라 고정 비율로는 맞출 수 없어서,
 *       효과가 있는 동안 매 틱 "원래 값 → ATTACK_SPEED"가 되는 수정자를 다시 계산해 붙이고, 효과가 사라지면 뗀다.</li>
 *   <li>같은 시간 동안 침묵({@link Silences}).</li>
 * </ul>
 */
public final class UnconsciousGazes {
	/** 무의식의 시선 중 공격 속도 (초당 꽉 찬 평타 횟수. 0.1 = 10초에 한 번). */
	public static final double ATTACK_SPEED = 0.1;
	private static final Identifier ATTACK_SPEED_ID = TouhouMod.id("effect.unconscious_gaze.attack_speed");

	/** 공격 속도 수정자를 붙인 대상 (효과가 사라지면 뗀다). */
	private static final Set<LivingEntity> AFFECTED = new HashSet<>();

	private UnconsciousGazes() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(UnconsciousGazes::tick);
	}

	/** seconds초 동안 무의식의 시선 + 침묵을 건다. */
	public static void apply(LivingEntity target, double seconds) {
		if (!MotionGuard.canCrowdControl(target)) {
			return;
		}
		Silences.apply(target, seconds);
		ModEffects.apply(target, ModEffects.UNCONSCIOUS_GAZE, seconds);
		if (target.hasEffect(ModEffects.UNCONSCIOUS_GAZE)) {
			AFFECTED.add(target);
			fixAttackSpeed(target);
		}
	}

	private static void tick(MinecraftServer server) {
		AFFECTED.removeIf(entity -> {
			if (entity.isRemoved() || !entity.isAlive() || !entity.hasEffect(ModEffects.UNCONSCIOUS_GAZE)
					|| !(entity.level() instanceof ServerLevel)) {
				AttributeInstance speed = entity.getAttribute(Attributes.ATTACK_SPEED);
				if (speed != null) {
					speed.removeModifier(ATTACK_SPEED_ID);
				}
				return true;
			}
			fixAttackSpeed(entity); // 레벨업 등으로 원래 값이 바뀌어도 그대로 ATTACK_SPEED
			return false;
		});
	}

	/** 공격 속도가 정확히 ATTACK_SPEED가 되도록 수정자를 다시 붙인다. */
	private static void fixAttackSpeed(LivingEntity entity) {
		AttributeInstance speed = entity.getAttribute(Attributes.ATTACK_SPEED);
		if (speed == null) {
			return;
		}
		AttributeModifier current = speed.getModifier(ATTACK_SPEED_ID);
		double withCurrent = speed.getValue();
		double original = current == null ? withCurrent : withCurrent / (1.0 + current.amount());
		if (original <= 0.0) {
			return;
		}
		double amount = ATTACK_SPEED / original - 1.0;
		if (current != null && Math.abs(current.amount() - amount) < 1.0E-6) {
			return;
		}
		speed.removeModifier(ATTACK_SPEED_ID);
		speed.addTransientModifier(new AttributeModifier(ATTACK_SPEED_ID, amount,
				AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
	}
}

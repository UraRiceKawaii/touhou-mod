package com.touhoumod.mixin;

import com.touhoumod.character.CharacterManager;
import com.touhoumod.effect.ModEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * 달리면서 점프할 때 앞으로 받는 추가 힘(바닐라 0.2)에 캐릭터 이동속도 배율을 곱한다.
 * 플레이어에게만 적용되고, 캐릭터가 없으면 배율 1이라 바닐라 그대로다. 점프 높이는 그대로다.
 */
@Mixin(LivingEntity.class)
public abstract class CharacterSprintJumpMixin {
	@ModifyConstant(method = "jumpFromGround", constant = @Constant(doubleValue = 0.2), require = 2)
	private double touhoumod$scaleSprintJumpBoost(double boost) {
		if ((Object) this instanceof Player player) {
			return boost * CharacterManager.speedMultiplier(player) * ModEffects.airSpeedMultiplier(player);
		}
		return boost;
	}
}

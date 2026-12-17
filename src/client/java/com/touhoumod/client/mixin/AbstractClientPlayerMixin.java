package com.touhoumod.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.touhoumod.effect.ModEffects;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 스킬을 쓰는 동안(충전, 방어 자세) 화면이 확대되지 않게 한다.
 * 바닐라는 이동 속도가 줄면 시야각을 좁히는데, 고정됨, 행동 불가가 이동 속도를 -100%로 만들기 때문에
 * 시야각 계산에서만 그 감소를 뺀 이동 속도를 쓴다 ({@link ModEffects#movementSpeedForFov}).
 * 실제 이동 속도는 그대로 막혀 있다. 궁극기 카메라 연출의 시야각(CameraMixin)은 영향을 받지 않는다.
 */
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin {
	@WrapOperation(method = "getFieldOfViewModifier", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/player/AbstractClientPlayer;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
	private double touhoumod$ignoreSkillSlowdownForFov(AbstractClientPlayer player, Holder<Attribute> attribute,
			Operation<Double> original) {
		if (attribute == Attributes.MOVEMENT_SPEED) {
			return ModEffects.movementSpeedForFov(player);
		}
		return original.call(player, attribute);
	}
}

package com.touhoumod.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 배고픔(포화도, 허기)에 의한 자연 회복을 막는다. 게임 규칙과 상관없이 항상 적용된다.
 * 회복 조건인 "다쳤는가?" 검사를 항상 false로 만들어 회복과 그에 따른 허기 소모가 둘 다 일어나지 않는다.
 * 굶주림 데미지, 포션, 재생 효과 등 다른 회복은 영향받지 않는다.
 */
@Mixin(FoodData.class)
public abstract class FoodDataMixin {
	@ModifyExpressionValue(method = "tick",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isHurt()Z"))
	private boolean touhoumod$disableFoodRegen(boolean isHurt) {
		return false;
	}
}

package com.touhoumod.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 플레이어의 낙하 데미지를 막는다. 높이, 게임 규칙과 상관없이 항상 적용된다.
 * (뾰족한 점적석 위로 떨어질 때도 낙하 판정이라 함께 막힌다.) 다른 데미지는 그대로 받는다.
 */
@Mixin(Player.class)
public abstract class PlayerMixin {
	@Inject(method = "causeFallDamage", at = @At("HEAD"), cancellable = true)
	private void touhoumod$noFallDamage(double fallDistance, float multiplier, DamageSource source,
			CallbackInfoReturnable<Boolean> cir) {
		cir.setReturnValue(false);
	}
}

package com.touhoumod.client.mixin;

import com.touhoumod.effect.ModEffects;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 고정됨, 기절 상태({@link ModEffects#blocksTurning})에서는 마우스를 움직여도 시야가 돌아가지 않는다. */
@Mixin(Entity.class)
public abstract class EntityTurnMixin {
	@Inject(method = "turn", at = @At("HEAD"), cancellable = true)
	private void touhoumod$lockView(double yaw, double pitch, CallbackInfo ci) {
		if ((Object) this instanceof LocalPlayer player && ModEffects.blocksTurning(player)) {
			ci.cancel();
		}
	}
}

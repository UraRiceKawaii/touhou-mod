package com.touhoumod.client.mixin;

import com.touhoumod.client.fx.BodyTints;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 플레이어 몸 색 ({@link BodyTints}): 불사 중 붉게. */
@Mixin(LivingEntityRenderer.class)
public abstract class BodyTintMixin {
	@Inject(method = "getModelTint", at = @At("RETURN"), cancellable = true)
	private void touhoumod$bodyTint(LivingEntityRenderState state, CallbackInfoReturnable<Integer> cir) {
		if (state instanceof AvatarRenderState avatar) {
			cir.setReturnValue(BodyTints.tint(avatar.id, cir.getReturnValue()));
		}
	}
}

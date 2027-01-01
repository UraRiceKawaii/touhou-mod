package com.touhoumod.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.touhoumod.client.wheelchair.SeatedPose;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 휠체어가 기울면 앉은 몸도 같이 기운다 (드리프트). */
@Mixin(AvatarRenderer.class)
public abstract class AvatarTiltMixin {
	@Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V",
			at = @At("TAIL"))
	private void touhoumod$tilt(AvatarRenderState state, PoseStack poseStack, float bodyRot, float scale,
			CallbackInfo ci) {
		float tilt = SeatedPose.tilt(state);
		if (tilt != 0f) {
			poseStack.rotateDegrees(Axis.ZP, -tilt);
		}
	}
}

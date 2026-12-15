package com.touhoumod.client.mixin;

import com.touhoumod.client.cutscene.CameraControl;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 궁극기 카메라 연출, 점령 시점 중에는 1인칭 손(든 아이템)을 그리지 않는다. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void touhoumod$hideHandInCutscene(CallbackInfo ci) {
		if (CameraControl.isDetached()) {
			ci.cancel();
		}
	}
}

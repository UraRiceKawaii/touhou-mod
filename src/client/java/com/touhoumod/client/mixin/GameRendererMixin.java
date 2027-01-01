package com.touhoumod.client.mixin;

import com.touhoumod.client.drive.DriveClient;
import com.touhoumod.client.scope.ScopeClient;
import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.scope.ScopeHud;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 궁극기 카메라 연출, 점령 시점, 조준경으로 조준하는 중에는 1인칭 손(든 아이템)을 그리지 않는다.
 * 조준 중에는 걷거나 맞을 때의 화면 흔들림도 없애 조준경 가운데와 탄착점이 어긋나지 않게 한다. 휠체어 주행 중에는 걷는 흔들림이 없다.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Shadow
	@Final
	private List<Identifier> requestedPostEffects;

	/** 조준 중에는 조준경 바깥을 흐리게 한다. */
	@Inject(method = "update", at = @At("TAIL"))
	private void touhoumod$blurAroundScope(CallbackInfo ci) {
		if (ScopeClient.aiming()) {
			requestedPostEffects.add(ScopeHud.BLUR);
		}
	}

	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void touhoumod$hideHandInCutscene(CallbackInfo ci) {
		if (CameraControl.isDetached() || ScopeClient.aiming()) {
			ci.cancel();
		}
	}

	@Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
	private void touhoumod$steadyScope(CallbackInfo ci) {
		if (ScopeClient.aiming()) {
			ci.cancel();
		}
	}

	@Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
	private void touhoumod$noWalkingBob(CallbackInfo ci) {
		if (ScopeClient.aiming() || DriveClient.driving()) {
			ci.cancel();
		}
	}
}

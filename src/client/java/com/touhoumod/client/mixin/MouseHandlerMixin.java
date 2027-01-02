package com.touhoumod.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.touhoumod.client.breakthrough.BreakthroughClient;
import com.touhoumod.client.scope.ScopeClient;
import com.touhoumod.client.view.ViewWatch;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 조준경으로 확대한 동안 마우스 감도를 배율만큼 낮춘다. 집중 돌파로 떠 있는 동안에는 몸 대신 그 시점을 돌린다. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Shadow
	private double accumulatedDX;
	@Shadow
	private double accumulatedDY;

	/** 저절로 도는 화면 감지: 실제로 들어온 마우스 이동량. */
	@Inject(method = "handleAccumulatedMovement", at = @At("HEAD"))
	private void touhoumod$watchMovement(CallbackInfo ci) {
		ViewWatch.mouseMoved(accumulatedDX, accumulatedDY);
	}

	@WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
	private void touhoumod$scopeSensitivity(LocalPlayer player, double yaw, double pitch, Operation<Void> original) {
		if (BreakthroughClient.turn(yaw)) {
			return;
		}
		double scale = ScopeClient.sensitivity();
		original.call(player, yaw * scale, pitch * scale);
	}
}

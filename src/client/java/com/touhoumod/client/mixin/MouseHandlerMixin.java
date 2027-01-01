package com.touhoumod.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.touhoumod.client.scope.ScopeClient;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 조준경으로 확대한 동안 마우스 감도를 배율만큼 낮춘다. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
	private void touhoumod$scopeSensitivity(LocalPlayer player, double yaw, double pitch, Operation<Void> original) {
		double scale = ScopeClient.sensitivity();
		original.call(player, yaw * scale, pitch * scale);
	}
}

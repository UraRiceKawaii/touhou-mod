package com.touhoumod.client.mixin;

import com.touhoumod.client.view.ViewWatch;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 내 플레이어의 방향이 바뀔 때마다 {@link ViewWatch}에 알린다 (저절로 도는 화면의 원인 찾기). */
@Mixin(Entity.class)
public abstract class ViewWatchMixin {
	@Shadow
	public abstract float getYRot();

	@Shadow
	public abstract float getXRot();

	@Inject(method = "setYRot", at = @At("HEAD"))
	private void touhoumod$watchYaw(float yaw, CallbackInfo ci) {
		if ((Object) this instanceof LocalPlayer && yaw != getYRot()) {
			ViewWatch.rotated();
		}
	}

	@Inject(method = "setXRot", at = @At("HEAD"))
	private void touhoumod$watchPitch(float pitch, CallbackInfo ci) {
		if ((Object) this instanceof LocalPlayer && pitch != getXRot()) {
			ViewWatch.rotated();
		}
	}
}

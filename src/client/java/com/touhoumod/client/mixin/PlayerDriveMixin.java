package com.touhoumod.client.mixin;

import com.touhoumod.client.drive.DriveClient;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 휠체어를 모는 동안에는 바닐라 걷기 대신 주행 물리로 움직인다 ({@link DriveClient}). */
@Mixin(Player.class)
public abstract class PlayerDriveMixin {
	@Inject(method = "travel", at = @At("HEAD"), cancellable = true)
	private void touhoumod$drive(Vec3 input, CallbackInfo ci) {
		if ((Object) this instanceof LocalPlayer player && DriveClient.travel(player)) {
			ci.cancel();
		}
	}
}

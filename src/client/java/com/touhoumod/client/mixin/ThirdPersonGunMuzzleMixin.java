package com.touhoumod.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.touhoumod.client.fx.GunMuzzles;
import com.touhoumod.skill.gun.GunHold;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 3인칭 플레이어 손에 든 총을 그리기 직전의 자세로 총구 위치를 기억한다 ({@link GunMuzzles}). */
@Mixin(ItemInHandLayer.class)
public abstract class ThirdPersonGunMuzzleMixin {
	@Inject(method = "submitArmWithItem", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
	private void touhoumod$gunMuzzle(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack stack,
			HumanoidArm arm, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
		GunHold hold = GunMuzzles.hold(stack);
		if (hold != null && state instanceof AvatarRenderState avatar) {
			GunMuzzles.captureThirdPerson(avatar.id, hold, item, arm == HumanoidArm.LEFT, pose);
		}
	}
}

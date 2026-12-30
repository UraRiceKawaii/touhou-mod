package com.touhoumod.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.touhoumod.client.fx.GunMuzzles;
import com.touhoumod.skill.gun.GunHold;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1인칭 손에 든 총을 그리기 직전의 자세로 총구 위치를 기억한다 ({@link GunMuzzles}). */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class FirstPersonGunMuzzleMixin {
	@Inject(method = "submitArmWithItem", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
	private void touhoumod$gunMuzzle(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands,
			float partialTick, float xRot, InteractionHand hand, float swing, ItemStack stack, float height,
			PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
		GunHold hold = GunMuzzles.hold(stack);
		if (hold != null && player.avatarRenderState != null) {
			boolean main = hand == InteractionHand.MAIN_HAND;
			GunMuzzles.captureFirstPerson(hold, main ? hands.mainHandRenderState : hands.offHandRenderState,
					hand.asArm(player.avatarRenderState.mainArm) == HumanoidArm.LEFT, pose);
		}
	}
}

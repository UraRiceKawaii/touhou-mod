package com.touhoumod.client.mixin;

import com.touhoumod.client.fx.BodyTints;
import com.touhoumod.client.fx.GunMuzzles;
import com.touhoumod.client.fx.ShieldWallEffect;
import com.touhoumod.client.fx.GunReloadPose;
import com.touhoumod.client.wheelchair.SeatedPose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 3인칭 플레이어 모습을 그리기 직전에 고친다: 양손 총의 반대손 총(겉모습만, 보조손 칸은 비어 있음), 불사와 회피의 몸 모습
 * ({@link BodyTints}).
 */
@Mixin(AvatarRenderer.class)
public abstract class AvatarLookMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
			at = @At("TAIL"))
	private void touhoumod$look(Avatar avatar, AvatarRenderState state, float partialTick, CallbackInfo ci) {
		BodyTints.modify(state);
		SeatedPose.prepare(avatar, state, partialTick); // 르무엔: 휠체어에 앉은 자세
		Float facing = ShieldWallEffect.facing(avatar.getId()); // 방패를 세운 동안 옆으로 걸어도 몸은 방패 쪽
		if (facing != null) {
			state.bodyRot = facing;
			state.yRot = 0f;
		}
		ItemStack main = avatar.getMainHandItem();
		if (!GunMuzzles.showsSecondGun(main, avatar.getOffhandItem())) {
			GunReloadPose.clear(state.id);
			return;
		}
		GunReloadPose.update(state.id, partialTick);
		boolean left = state.mainArm == HumanoidArm.RIGHT; // 반대손이 왼손인지
		Minecraft.getInstance().getItemModelResolver().updateForLiving(
				left ? state.leftHandItemState : state.rightHandItemState, main,
				left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, avatar);
		if (left) {
			state.leftHandItemStack = main.copy();
			state.leftArmPose = state.rightArmPose;
		} else {
			state.rightHandItemStack = main.copy();
			state.rightArmPose = state.leftArmPose;
		}
	}
}

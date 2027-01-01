package com.touhoumod.client.mixin;

import com.touhoumod.client.fx.GunReloadPose;
import com.touhoumod.client.fx.HeldShieldPose;
import com.touhoumod.client.wheelchair.SeatedPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 양손 총 장전 중 두 팔을 함께 내리고 ({@link GunReloadPose}), 손에 든 방패는 앞으로 세운다 ({@link HeldShieldPose}). */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
	private void touhoumod$reloadPose(AvatarRenderState state, CallbackInfo ci) {
		SeatedPose.apply((HumanoidModel<?>) (Object) this, state);
		HeldShieldPose.apply((HumanoidModel<?>) (Object) this, state);
		float angle = GunReloadPose.angle(state.id);
		if (angle > 0f) {
			HumanoidModel<?> model = (HumanoidModel<?>) (Object) this;
			model.rightArm.xRot += angle;
			model.leftArm.xRot += angle;
		}
	}
}

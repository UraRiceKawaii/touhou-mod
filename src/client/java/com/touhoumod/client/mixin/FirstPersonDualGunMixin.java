package com.touhoumod.client.mixin;

import com.touhoumod.client.fx.GunMuzzles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1인칭 양손 총: 보조손이 비어 있으면 반대손에도 같은 총을 그린다 (겉모습만). 손 높이를 주로 쓰는 손과 똑같이 맞추므로
 * 아이템을 바꿔 들 때와 장전할 때({@link FirstPersonReloadMixin}) 두 총이 함께 움직인다.
 */
@Mixin(FirstPersonHandsAndItems.class)
public abstract class FirstPersonDualGunMixin {
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void touhoumod$secondGun(LocalPlayer player, float partialTick, FirstPersonHandsAndItemsRenderState state,
			CallbackInfo ci) {
		if (!GunMuzzles.showsSecondGun(state.mainHandItem, state.offHandItem)) {
			return;
		}
		ItemDisplayContext context = player.getMainArm() == HumanoidArm.RIGHT
				? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
		Minecraft.getInstance().getItemModelResolver().updateForTopItem(state.offHandRenderState, state.mainHandItem,
				context, player.level(), player, player.getId() + context.ordinal());
		state.offHandItem = state.mainHandItem;
		state.offHandHeight = state.mainHandHeight;
		state.oldOffHandHeight = state.oldMainHandHeight;
		state.offHandSwapScale = state.mainHandSwapScale;
		state.offHandUseDuration = state.mainHandUseDuration;
		state.offHandChargeDuration = state.mainHandChargeDuration;
	}
}

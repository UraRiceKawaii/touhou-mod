package com.touhoumod.client.mixin;

import com.touhoumod.client.wheelchair.WheelchairPreviewLayer;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 인벤토리 화면의 작은 플레이어 모습이라고 표시한다 (르무엔의 휠체어를 함께 그리게). */
@Mixin(InventoryScreen.class)
public abstract class InventoryPreviewMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;",
			at = @At("RETURN"))
	private static void touhoumod$markPreview(LivingEntity entity, CallbackInfoReturnable<EntityRenderState> cir) {
		WheelchairPreviewLayer.markInScreen(cir.getReturnValue());
	}
}

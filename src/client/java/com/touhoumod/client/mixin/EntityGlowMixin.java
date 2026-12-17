package com.touhoumod.client.mixin;

import com.touhoumod.client.hatate.HatateClient;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 내 화면에서만 발광 테두리를 그린다: 하타테 카메라 모드 중 뷰파인더에 찍히는 상대 ({@link HatateClient}). */
@Mixin(Minecraft.class)
public abstract class EntityGlowMixin {
	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void touhoumod$highlight(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (HatateClient.isHighlighted(entity)) {
			cir.setReturnValue(true);
		}
	}
}

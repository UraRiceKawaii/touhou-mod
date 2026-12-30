package com.touhoumod.client.mixin;

import com.touhoumod.client.fx.GunEffects;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1인칭 장전 모션: 총을 장전하는 동안 손에 든 아이템이 아래로 내려가 있다가, 장전이 끝나면 바닐라 처리로 다시 올라온다.
 * (바닐라가 아이템을 바꿔 들 때 쓰는 손 높이를 그대로 쓴다. 이전 틱 높이와 보간되어 부드럽게 움직인다.)
 */
@Mixin(FirstPersonHandsAndItems.class)
public abstract class FirstPersonReloadMixin {
	/** 장전 중 손 높이 (1 = 평소, 0 = 화면 밖). */
	@Unique
	private static final float RELOAD_HEIGHT = 0.3f;
	/** 한 틱에 움직이는 최대 높이. */
	@Unique
	private static final float RELOAD_STEP = 0.3f;

	@Shadow
	private float mainHandHeight;

	@Inject(method = "tick", at = @At("TAIL"))
	private void touhoumod$reloadDip(LocalPlayer player, CallbackInfo ci) {
		if (GunEffects.reloading()) {
			mainHandHeight += Mth.clamp(RELOAD_HEIGHT - mainHandHeight, -RELOAD_STEP, RELOAD_STEP);
		}
	}
}

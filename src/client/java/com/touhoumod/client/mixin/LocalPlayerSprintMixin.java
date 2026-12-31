package com.touhoumod.client.mixin;

import com.touhoumod.effect.ModEffects;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 달리기가 막힌 동안({@link ModEffects#blocksJumpAndSprint}) 앞 키 두 번 누르기로도 달릴 수 없고, 달리던 중이면 멈춘다. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerSprintMixin {
	@Inject(method = "isSprintingPossible", at = @At("HEAD"), cancellable = true)
	private void touhoumod$noSprint(CallbackInfoReturnable<Boolean> cir) {
		if (ModEffects.blocksJumpAndSprint((LocalPlayer) (Object) this)) {
			cir.setReturnValue(false);
		}
	}
}

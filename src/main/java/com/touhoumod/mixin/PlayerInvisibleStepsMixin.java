package com.touhoumod.mixin;

import com.touhoumod.effect.Invisibility;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 투명화 중 플레이어의 발소리(헤엄 소리 포함)를 서버가 내지 않는다 ({@link InvisibleStepsMixin}). */
@Mixin(Player.class)
public abstract class PlayerInvisibleStepsMixin {
	@Inject(method = "playStepSound", at = @At("HEAD"), cancellable = true)
	private void touhoumod$silentStep(BlockPos pos, BlockState state, CallbackInfo ci) {
		if (Invisibility.silentOnServer((Player) (Object) this)) {
			ci.cancel();
		}
	}
}

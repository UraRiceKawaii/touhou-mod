package com.touhoumod.mixin;

import com.touhoumod.effect.Invisibility;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 투명화({@link Invisibility}) 중에는 서버가 발소리를 내지 않는다 (다른 플레이어에게 들리지 않음).
 * 본인 화면의 발소리는 본인 클라이언트가 따로 내므로 그대로 들린다.
 * 플레이어는 보통 발소리를 덮어쓰므로 {@link PlayerInvisibleStepsMixin}도 같이 막는다.
 */
@Mixin(Entity.class)
public abstract class InvisibleStepsMixin {
	@Inject(method = "playStepSound", at = @At("HEAD"), cancellable = true)
	private void touhoumod$silentStep(BlockPos pos, BlockState state, CallbackInfo ci) {
		if (Invisibility.silentOnServer((Entity) (Object) this)) {
			ci.cancel();
		}
	}

	@Inject(method = "playCombinationStepSounds", at = @At("HEAD"), cancellable = true)
	private void touhoumod$silentCombination(BlockState primary, BlockState secondary, CallbackInfo ci) {
		if (Invisibility.silentOnServer((Entity) (Object) this)) {
			ci.cancel();
		}
	}

	@Inject(method = "playMuffledStepSound", at = @At("HEAD"), cancellable = true)
	private void touhoumod$silentMuffled(BlockState state, CallbackInfo ci) {
		if (Invisibility.silentOnServer((Entity) (Object) this)) {
			ci.cancel();
		}
	}
}

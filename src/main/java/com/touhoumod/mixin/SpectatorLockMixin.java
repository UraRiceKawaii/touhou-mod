package com.touhoumod.mixin;

import com.touhoumod.match.Spectators;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 게임 중 관전 유저는 관전 모드 밖으로 바꿀 수 없다. /gamemode(OP가 남에게 쓰는 것 포함), F3+F4, /defaultgamemode 강제 등
 * 게임 모드를 바꾸는 길은 모두 {@link ServerPlayer#setGameMode}를 지난다. 규칙은 {@link Spectators}.
 */
@Mixin(ServerPlayer.class)
public abstract class SpectatorLockMixin {
	@Inject(method = "setGameMode", at = @At("HEAD"), cancellable = true)
	private void touhoumod$lockSpectator(GameType mode, CallbackInfoReturnable<Boolean> cir) {
		if (Spectators.blocksGameModeChange((ServerPlayer) (Object) this, mode)) {
			cir.setReturnValue(false);
		}
	}
}

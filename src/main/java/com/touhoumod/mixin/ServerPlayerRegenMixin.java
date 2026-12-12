package com.touhoumod.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 평화로움 난이도의 자동 체력 회복을 막는다. 게임 규칙과 상관없이 항상 적용된다.
 * (평화로움에서 배고픔이 채워지는 것은 그대로 둔다.)
 */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerRegenMixin {
	@WrapWithCondition(method = "tickRegeneration",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;heal(F)V"))
	private boolean touhoumod$disablePeacefulRegen(ServerPlayer self, float amount) {
		return false;
	}
}

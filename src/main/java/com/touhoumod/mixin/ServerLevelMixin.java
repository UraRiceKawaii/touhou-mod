package com.touhoumod.mixin;

import com.touhoumod.settings.TouhouSettings;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 몹 자연 스폰 설정이 꺼져 있으면 특수 자연 스폰도 막는다
 * (약탈자 순찰대, 팬텀, 마을 고양이, 떠돌이 상인, 좀비 포위 등).
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
	@Inject(method = "tickCustomSpawners", at = @At("HEAD"), cancellable = true)
	private void touhoumod$noCustomSpawners(boolean spawnEnemies, CallbackInfo ci) {
		if (!TouhouSettings.mobSpawn()) {
			ci.cancel();
		}
	}
}

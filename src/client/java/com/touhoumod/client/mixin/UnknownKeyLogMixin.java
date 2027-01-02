package com.touhoumod.client.mixin;

import com.touhoumod.TouhouMod;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 알아보지 못하는 키가 들어오면 게임을 켠 뒤 처음 한 번만 로그에 남긴다 (무시하는 것은 {@link UnknownKeyMixin}). */
@Mixin(KeyboardHandler.class)
public abstract class UnknownKeyLogMixin {
	@Unique
	private static boolean touhoumod$logged;

	@Inject(method = "keyPress", at = @At("HEAD"))
	private void touhoumod$logUnknownKey(long handle, int action, KeyEvent event, CallbackInfo ci) {
		if (action == 1 && event.key() == 0 && !touhoumod$logged) {
			touhoumod$logged = true;
			TouhouMod.LOGGER.info("[알 수 없는 키] 무시함: 키 코드 {}, 조합 {}", event.keycode(), event.modifiers());
		}
	}
}

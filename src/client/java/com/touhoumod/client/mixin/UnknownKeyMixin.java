package com.touhoumod.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 게임이 알아보지 못하는 키(0번)를 무시한다.
 *
 * <p>바닐라는 지정하지 않은 조작을 모두 0번 키에 등록해 두어서, 0번으로 들어오는 키를 누르면 지정하지 않은 조작이 한꺼번에 눌린다.
 * 그중 시네마틱 카메라가 켜지면 마우스를 멈춰도 화면이 천천히 더 돌고, 게임을 껐다 켤 때까지 재접속해도 남는다.
 */
@Mixin(KeyMapping.class)
public abstract class UnknownKeyMixin {
	@Inject(method = "click", at = @At("HEAD"), cancellable = true)
	private static void touhoumod$ignoreUnknownClick(InputConstants.Key key, CallbackInfo ci) {
		if (key.equals(InputConstants.UNKNOWN)) {
			ci.cancel();
		}
	}

	@Inject(method = "set", at = @At("HEAD"), cancellable = true)
	private static void touhoumod$ignoreUnknownState(InputConstants.Key key, boolean down, CallbackInfo ci) {
		if (key.equals(InputConstants.UNKNOWN)) {
			ci.cancel();
		}
	}
}

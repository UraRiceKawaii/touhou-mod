package com.touhoumod.client.mixin;

import com.touhoumod.client.view.HurtShake;
import net.minecraft.client.player.LocalPlayer;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 데미지 없이 체력만 깎일 때(체력을 쓰는 스킬 등)도 바닐라는 화면을 흔든다. 그것도 같은 규칙({@link HurtShake})을 따른다. */
@Mixin(LocalPlayer.class)
public abstract class HealthLossShakeMixin {
	@Inject(method = "hurtTo", at = @At(value = "FIELD",
			target = "Lnet/minecraft/client/player/LocalPlayer;hurtTime:I", opcode = Opcodes.PUTFIELD))
	private void touhoumod$shakeView(float newHealth, CallbackInfo ci) {
		HurtShake.hit((LocalPlayer) (Object) this);
	}
}

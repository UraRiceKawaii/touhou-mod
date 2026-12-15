package com.touhoumod.client.mixin;

import com.touhoumod.effect.ModEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 고정됨(ROOTED), 행동 불가(ACTION_LOCK: 스킬 선딜, 후딜) 상태에서는 이동 키 입력(앞뒤좌우, 점프, 달리기)을 모두 무시한다.
 * 속도 속성만으로는 막히지 않는 수영, 사다리, 비행 이동까지 클라이언트에서 막아,
 * 서버의 되돌리기(RootedEnforcer)가 일어나지 않고 화면이 흔들리지 않게 한다. 웅크리기는 허용.
 */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends ClientInput {
	@Inject(method = "tick", at = @At("TAIL"))
	private void touhoumod$blockMovementWhileLocked(CallbackInfo ci) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null && (player.hasEffect(ModEffects.ROOTED) || player.hasEffect(ModEffects.ACTION_LOCK))) {
			this.keyPresses = new Input(false, false, false, false, false, this.keyPresses.shift(), false);
			this.moveVector = Vec2.ZERO;
		}
	}
}

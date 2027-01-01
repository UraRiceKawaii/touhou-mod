package com.touhoumod.client.mixin;

import com.touhoumod.client.race.RaceClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 레이싱에 나간 사람의 화면에서만 하늘을 해 질 녘으로 바꾼다. 서버의 시간과 다른 사람의 화면은 그대로다. */
@Mixin(targets = "net.minecraft.client.ClientClockManager$ClientClockInstance")
public abstract class RaceDuskMixin {
	/** 해가 지평선 가까이 걸린 시각 (하루 24000틱, 정오 6000). 색은 {@link RaceSkyMixin}. */
	@Unique
	private static final long TOUHOUMOD$DUSK = 12300L;

	@Inject(method = "totalTicks", at = @At("HEAD"), cancellable = true)
	private void touhoumod$dusk(CallbackInfoReturnable<Long> cir) {
		if (RaceClient.active()) {
			cir.setReturnValue(TOUHOUMOD$DUSK);
		}
	}
}

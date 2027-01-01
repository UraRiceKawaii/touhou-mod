package com.touhoumod.client.mixin;

import com.touhoumod.client.race.RaceClient;
import com.touhoumod.client.race.RaceSky;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 레이싱에 나간 사람의 화면에서만 하늘, 안개, 햇빛을 따뜻한 해 질 녘 색({@link RaceSky})으로 바꾼다. */
@Mixin(EnvironmentAttributeProbe.class)
public abstract class RaceSkyMixin {
	@Inject(method = "getValue", at = @At("HEAD"), cancellable = true)
	private void touhoumod$duskColor(EnvironmentAttribute<?> attribute, float partialTick,
			CallbackInfoReturnable<Object> cir) {
		if (RaceClient.active()) {
			Object value = RaceSky.value(attribute);
			if (value != null) {
				cir.setReturnValue(value);
			}
		}
	}
}

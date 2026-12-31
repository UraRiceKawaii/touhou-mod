package com.touhoumod.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.touhoumod.client.fx.FieldWeatherView;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 게임 필드의 비, 눈 ({@link FieldWeatherView}): 화면에 보이는 비 세기만 높인다. 저장된 값과 서버의 날씨는 그대로다. */
@Mixin(Level.class)
public abstract class FieldRainMixin {
	@ModifyReturnValue(method = "getRainLevel", at = @At("RETURN"))
	private float touhoumod$fieldRain(float original, float partialTick) {
		return (Object) this instanceof ClientLevel level
				? FieldWeatherView.rainLevel(level, original, partialTick) : original;
	}
}

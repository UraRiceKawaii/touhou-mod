package com.touhoumod.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.touhoumod.client.fx.FieldWeatherView;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 게임 필드의 비, 눈 ({@link FieldWeatherView}): 바이옴과 상관없이 필드 안에만 그 날씨가 내린다. */
@Mixin(ClientLevel.class)
public abstract class FieldPrecipitationMixin {
	@ModifyReturnValue(method = "getPrecipitationAt", at = @At("RETURN"))
	private Biome.Precipitation touhoumod$fieldPrecipitation(Biome.Precipitation original, BlockPos pos) {
		ClientLevel level = (ClientLevel) (Object) this;
		return FieldWeatherView.precipitation(level, pos, original);
	}
}

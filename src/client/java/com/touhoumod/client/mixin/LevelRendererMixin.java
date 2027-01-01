package com.touhoumod.client.mixin;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.touhoumod.client.render.WheelchairRender;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 단단한 물체를 그리는 단계의 마지막에 휠체어를 함께 그린다 ({@link WheelchairRender}). */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	@Inject(method = "executeSolid", at = @At("TAIL"))
	private void touhoumod$drawWheelchairs(ChunkSectionsToRender chunks, FeatureRenderDispatcher.PreparedFrame frame,
			RenderPass pass, CallbackInfo ci) {
		WheelchairRender.draw(pass);
	}
}

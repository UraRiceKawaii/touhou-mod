package com.touhoumod.client.mixin;

import com.touhoumod.client.cutscene.CutsceneDirector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 궁극기 연출이 시전자를 다른 자리에 그릴 때({@link CutsceneDirector#body}) 그리는 위치만 바꾼다. 실제 위치는 그대로. */
@Mixin(EntityRenderer.class)
public abstract class CutsceneBodyMixin {
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void touhoumod$diveBody(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
		CutsceneDirector.Body body = CutsceneDirector.body(entity, partialTick);
		if (body != null && body.visible()) {
			state.x = body.position().x;
			state.y = body.position().y;
			state.z = body.position().z;
		}
	}
}

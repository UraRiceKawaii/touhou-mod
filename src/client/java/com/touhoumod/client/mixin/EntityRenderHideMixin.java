package com.touhoumod.client.mixin;

import com.touhoumod.client.cutscene.CutsceneDirector;
import com.touhoumod.client.fx.InvisibleClient;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 투명화 중인 상대는 내 화면에 통째로 그리지 않는다: 몸, 들고 있는 아이템, 갑옷, 이름표, 그림자, 불 모두.
 * (바닐라 투명화는 들고 있는 아이템과 갑옷이 보이므로 렌더 자체를 건너뛴다.) 같은 팀이면 그대로 그린다(반투명).
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderHideMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void touhoumod$hideInvisibleEnemies(Entity entity, Frustum frustum, double camX, double camY,
			double camZ, float partialTick, CallbackInfoReturnable<Boolean> cir) {
		if (InvisibleClient.hiddenFromMe(entity)) {
			cir.setReturnValue(false);
			return;
		}
		// 컷신에서 떨어지는 모습: 그리는 자리가 실제 위치와 다르므로 화면 밖 검사를 건너뛴다
		CutsceneDirector.Body body = CutsceneDirector.body(entity, partialTick);
		if (body != null) {
			cir.setReturnValue(body.visible());
		}
	}
}

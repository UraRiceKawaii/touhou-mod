package com.touhoumod.client.mixin;

import com.touhoumod.client.cutscene.CutsceneDirector;
import com.touhoumod.client.fx.DustBlindView;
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
		if (CutsceneDirector.hidesBody(entity, partialTick)) { // 컷신이 시전자 대신 떨어지는 에너지를 보여 준다
			cir.setReturnValue(false);
			return;
		}
		if (DustBlindView.hides(entity)) { // 황사: 시야 밖의 상대는 이름표까지 보이지 않는다
			cir.setReturnValue(false);
		}
	}
}

package com.touhoumod.client.mixin;

import com.touhoumod.client.fx.InvisibleClient;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 투명화({@link InvisibleClient}) 중인 엔티티를 클라이언트에서 바닐라 투명 상태처럼 다룬다.
 * 같은 팀과 본인에게는 "투명하지만 보임"(반투명으로 그려짐), 상대에게는 "보이지 않음".
 * 상대 화면에서는 질주 파티클도 나오지 않는다. 몸 자체는 {@link EntityRenderHideMixin}이 통째로 그리지 않는다.
 * (통합 서버도 같은 클래스를 쓰므로 클라이언트 월드의 엔티티에만 적용한다.)
 */
@Mixin(Entity.class)
public abstract class EntityInvisibilityMixin {
	@Inject(method = "isInvisible", at = @At("HEAD"), cancellable = true)
	private void touhoumod$markedInvisible(CallbackInfoReturnable<Boolean> cir) {
		if (InvisibleClient.isMarked((Entity) (Object) this)) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "isInvisibleTo", at = @At("HEAD"), cancellable = true)
	private void touhoumod$invisibleToEnemies(Player viewer, CallbackInfoReturnable<Boolean> cir) {
		Entity self = (Entity) (Object) this;
		if (InvisibleClient.isMarked(self)) {
			cir.setReturnValue(InvisibleClient.hiddenFrom(self, viewer));
		}
	}

	@Inject(method = "canSpawnSprintParticle", at = @At("HEAD"), cancellable = true)
	private void touhoumod$noSprintParticles(CallbackInfoReturnable<Boolean> cir) {
		if (InvisibleClient.hiddenFromMe((Entity) (Object) this)) {
			cir.setReturnValue(false);
		}
	}
}

package com.touhoumod.client.mixin;

import com.touhoumod.client.fx.StatusMarkersClient;
import com.touhoumod.effect.ModEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 주행 중인 휠체어와는 바닐라의 "겹친 엔티티끼리 밀어내기"를 하지 않는다: 휠체어는 강제 이동에 면역이고,
 * 부딪힌 적은 서버가 정한 거리만큼만 밀린다. 플레이어의 움직임은 각자의 클라이언트가 계산하므로 여기서 막는다.
 */
@Mixin(LivingEntity.class)
public abstract class DriveCrowdingMixin {
	@Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
	private void touhoumod$noCrowding(Entity entity, CallbackInfo ci) {
		if (entity.level().isClientSide()) {
			var drivers = StatusMarkersClient.holders(ModEffects.DRIVING);
			if (drivers.contains(entity.getId()) || drivers.contains(((Entity) (Object) this).getId())) {
				ci.cancel();
			}
		}
	}
}

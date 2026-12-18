package com.touhoumod.mixin;

import com.touhoumod.event.EnemyHits;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 플레이어가 맞을 때마다 {@link EnemyHits}에 알린다: hurtServer의 원래 반환 지점마다 (무적 시간에 무시되고 일찍 끝난 경우 포함).
 * Fabric ALLOW_DAMAGE로 공격이 막혀(부활 보호 등) 중간에 취소된 경우는 원래 반환 지점을 지나지 않으므로 알리지 않는다.
 */
@Mixin(LivingEntity.class)
public abstract class EnemyHitMixin {
	@Inject(method = "hurtServer", at = @At("RETURN"))
	private void touhoumod$notifyEnemyHit(ServerLevel level, DamageSource source, float amount,
			CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof ServerPlayer victim) {
			EnemyHits.onHurt(victim, level, source, amount);
		}
	}
}

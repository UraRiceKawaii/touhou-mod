package com.touhoumod.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.touhoumod.combat.Knockbacks;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 데미지에 딸린 기본 넉백({@code hurtServer} → dealDefaultKnockback)에 {@link Knockbacks} 규칙을 적용한다:
 * 스킬 데미지는 넉백 없음, 평타는 게이지와 대상별 쿨타임을 따르고 세기를 바꿀 수 있다.
 */
@Mixin(LivingEntity.class)
public abstract class DefaultKnockbackMixin {
	/** 지금 주는 기본 넉백의 세기 배율 (dealDefaultKnockback 안에서만 1이 아닐 수 있다). */
	@Unique
	private double touhoumod$knockbackScale = 1.0;

	@WrapOperation(method = "hurtServer", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/LivingEntity;dealDefaultKnockback(Lnet/minecraft/world/damagesource/DamageSource;FZ)V"))
	private void touhoumod$ruleDefaultKnockback(LivingEntity self, DamageSource source, float amount, boolean flag,
			Operation<Void> original) {
		double scale = Knockbacks.defaultKnockbackScale(self, source);
		if (scale <= 0.0) {
			return;
		}
		double previous = touhoumod$knockbackScale;
		touhoumod$knockbackScale = scale;
		try {
			original.call(self, source, amount, flag);
		} finally {
			touhoumod$knockbackScale = previous;
		}
	}

	@WrapOperation(method = "dealDefaultKnockback", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/LivingEntity;knockback(DDDLnet/minecraft/world/damagesource/DamageSource;F)V"))
	private void touhoumod$scaleDefaultKnockback(LivingEntity self, double strength, double dx, double dz,
			DamageSource source, float amount, Operation<Void> original) {
		original.call(self, strength * touhoumod$knockbackScale, dx, dz, source, amount);
	}
}

package com.touhoumod.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.touhoumod.combat.Knockbacks;
import com.touhoumod.skill.tenshi.TenshiWeather;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 평타 넉백 규칙({@link Knockbacks}): 평타 하나를 {@link Knockbacks#duringMelee}로 감싸고,
 * 달리기/마법 부여 추가 넉백과 휩쓸기 넉백도 같은 게이지 조건과 대상별 쿨타임을 따르게 한다.
 * 기본 넉백은 {@link DefaultKnockbackMixin}이 맡는다.
 */
@Mixin(Player.class)
public abstract class MeleeKnockbackMixin {
	@WrapMethod(method = "attack")
	private void touhoumod$trackMelee(Entity target, Operation<Void> original) {
		Player self = (Player) (Object) this;
		float charge = self.getAttackStrengthScale(0.5f); // 바닐라가 쓰는 값과 같다 (평타 처리 중에 0으로 돌아간다)
		Knockbacks.duringMelee(self, charge, () -> {
			original.call(target);
			return null;
		});
	}

	@WrapOperation(method = "attack", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/player/Player;causeExtraKnockback(Lnet/minecraft/world/entity/Entity;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/damagesource/DamageSource;FZ)V"))
	private void touhoumod$ruleExtraKnockback(Player self, Entity target, float strength, Vec3 oldMovement,
			DamageSource source, float damage, boolean flag, Operation<Void> original) {
		Knockbacks.Melee melee = Knockbacks.meleeBy(self);
		if (melee == null) {
			original.call(self, target, strength, oldMovement, source, damage, flag);
			return;
		}
		// 바닐라 세기 = 넉백 속성/마법 부여 + (게이지 0.9 초과로 달리며 때리면 0.5). 달리기 몫만 설정값으로 바꾼다.
		boolean vanillaSprint = self.isSprinting() && melee.charge() > Knockbacks.VANILLA_STRONG_CHARGE;
		float base = strength - (vanillaSprint ? Knockbacks.VANILLA_SPRINT_STRENGTH : 0.0f);
		float ruled = melee.allows(target)
				? Math.max(0.0f, base) + (self.isSprinting() ? Knockbacks.MELEE_SPRINT_STRENGTH : 0.0f)
				: 0.0f; // 0이어도 호출은 한다: 맞은 플레이어에게 움직임을 바로 보내는 바닐라 처리가 이 안에 있다
		TenshiWeather.beforeExtraKnockback(target, ruled); // 텐시 장마: 더 밀려남
		original.call(self, target, ruled, oldMovement, source, damage, flag);
	}

	@WrapOperation(method = "doSweepAttack", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/LivingEntity;knockback(DDDLnet/minecraft/world/damagesource/DamageSource;F)V"))
	private void touhoumod$ruleSweepKnockback(LivingEntity target, double strength, double dx, double dz,
			DamageSource source, float amount, Operation<Void> original) {
		Knockbacks.Melee melee = Knockbacks.meleeBy((Player) (Object) this);
		if (melee == null) {
			original.call(target, strength, dx, dz, source, amount);
			return;
		}
		if (melee.allows(target)) {
			original.call(target, Knockbacks.MELEE_SWEEP_STRENGTH, dx, dz, source, amount);
		}
	}
}

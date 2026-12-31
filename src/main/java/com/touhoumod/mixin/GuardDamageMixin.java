package com.touhoumod.mixin;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.skill.DefenseStanceSkill;
import com.touhoumod.skill.GuardSkill;
import com.touhoumod.skill.HungerPassiveSkill;
import com.touhoumod.skill.hoshino.HoshinoModes;
import com.touhoumod.skill.tenshi.TenshiWeather;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 피해 상한(GUARD) 효과: 받는 데미지를 방어구 계산 전에 상한값으로 줄인다.
 * 방어 태세(DEFENSE_STANCE) 효과: 받는 데미지를 방어구 계산 전에 비율로 줄인다 ({@link DefenseStanceSkill}).
 * 분노(준코 패시브): 공격자의 잃은 체력만큼 데미지를 먼저 늘린다 ({@link HungerPassiveSkill#applyRage}).
 * 방어 자세 중인 플레이어가 공격을 받는 순간 가드 성공음과 반격을 처리하게 알린다 ({@link GuardSkill#onGuardedHit}).
 */
@Mixin(LivingEntity.class)
public abstract class GuardDamageMixin {
	@Inject(method = "hurtServer", at = @At("HEAD"))
	private void touhoumod$guardCounter(ServerLevel level, DamageSource source, float amount,
			CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof ServerPlayer player && player.hasEffect(ModEffects.GUARD)) {
			GuardSkill.onGuardedHit(player, source);
		}
	}

	@ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
	private float touhoumod$capDamage(float amount, ServerLevel level, DamageSource source) {
		LivingEntity self = (LivingEntity) (Object) this;
		amount = HungerPassiveSkill.applyRage(source, amount); // 준코 분노: 상대의 데미지 감소보다 먼저
		amount = TenshiWeather.boost(self, source, amount); // 텐시 쾌청: 평타 데미지 증가
		if (amount > ModEffects.GUARD_DAMAGE_CAP && self.hasEffect(ModEffects.GUARD)) {
			return ModEffects.GUARD_DAMAGE_CAP; // 막는 소리(가드 성공음)는 GuardSkill.onGuardedHit에서 낸다
		}
		amount = HoshinoModes.reduceFrontDamage(self, source, amount); // 호시노 방어모드: 정면 데미지 감소
		if (self.hasEffect(ModEffects.DEFENSE_STANCE)) {
			// 방어 태세: 모든 데미지를 방어구 계산 전에 줄인다 (막는 소리는 실제로 맞았을 때 DefenseStanceSkill이 낸다)
			return amount * DefenseStanceSkill.damageTakenMultiplier(self);
		}
		return amount;
	}
}

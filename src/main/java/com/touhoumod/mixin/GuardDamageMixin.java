package com.touhoumod.mixin;

import com.touhoumod.effect.ModEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** 피해 상한(GUARD) 효과: 받는 데미지를 방어구 계산 전에 상한값으로 줄이고, 막는 소리를 낸다. */
@Mixin(LivingEntity.class)
public abstract class GuardDamageMixin {
	@ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
	private float touhoumod$capDamage(float amount) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (amount > ModEffects.GUARD_DAMAGE_CAP && self.hasEffect(ModEffects.GUARD)) {
			if (self.level() instanceof ServerLevel serverLevel) {
				ModEffects.GUARD_BLOCK_SOUND.play(serverLevel, self.position());
			}
			return ModEffects.GUARD_DAMAGE_CAP;
		}
		return amount;
	}
}

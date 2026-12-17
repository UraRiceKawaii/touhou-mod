package com.touhoumod.mixin;

import com.touhoumod.effect.ModEffects;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 행동 불가({@link ModEffects#STUNNED}), 기절({@link ModEffects#DAZED})에 걸린 몹은 인공지능(목표, 길 찾기, 이동, 공격, 점프)이 멈춘다.
 * 남아 있던 이동 입력도 지워서 제자리에 선다. 밀려나는 것(스킬이 직접 옮기는 것)과 중력은 그대로다.
 */
@Mixin(Mob.class)
public abstract class MobStunMixin {
	@Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
	private void touhoumod$stunned(CallbackInfo ci) {
		Mob mob = (Mob) (Object) this;
		if (mob.hasEffect(ModEffects.STUNNED) || mob.hasEffect(ModEffects.DAZED)) {
			mob.xxa = 0.0f;
			mob.zza = 0.0f;
			mob.setJumping(false);
			mob.getNavigation().stop();
			ci.cancel();
		}
	}
}

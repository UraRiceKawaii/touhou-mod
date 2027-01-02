package com.touhoumod.client.mixin;

import com.touhoumod.client.view.HurtShake;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 맞았다는 소식이 오면 화면 흔들림 규칙({@link HurtShake})에 알린다. */
@Mixin(LivingEntity.class)
public abstract class HurtShakeMixin {
	@Inject(method = "handleDamageEvent", at = @At("TAIL"))
	private void touhoumod$shakeView(DamageSource source, CallbackInfo ci) {
		HurtShake.hit((LivingEntity) (Object) this);
	}
}

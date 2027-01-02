package com.touhoumod.mixin;

import com.touhoumod.effect.HiddenBodies;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 몸이 사라진 상태({@link HiddenBodies})에서는 가리킬 수 없고, 서로 밀지 않는다. 서버와 클라이언트 양쪽에 적용된다. */
@Mixin(LivingEntity.class)
public abstract class HiddenBodyMixin {
	@Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
	private void touhoumod$notPickable(CallbackInfoReturnable<Boolean> cir) {
		if (HiddenBodies.hidden((LivingEntity) (Object) this)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
	private void touhoumod$notPushable(CallbackInfoReturnable<Boolean> cir) {
		if (HiddenBodies.hidden((LivingEntity) (Object) this)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
	private void touhoumod$pushesNobody(CallbackInfo ci) {
		if (HiddenBodies.hidden((LivingEntity) (Object) this)) {
			ci.cancel();
		}
	}
}

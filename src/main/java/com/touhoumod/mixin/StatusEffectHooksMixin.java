package com.touhoumod.mixin;

import com.touhoumod.TouhouMod;
import com.touhoumod.effect.MotionGuard;
import com.touhoumod.effect.StatusDisplay;
import com.touhoumod.effect.StatusMarkers;
import com.touhoumod.skill.PanoramaShotSkill;
import com.touhoumod.skill.SkillCasts;
import com.touhoumod.skill.StalkSkill;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.zone.ZoneCapture;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * CC(행동 방해)에 걸리는 순간 유지형 스킬을 끊는다. 새로 걸릴 때와 이미 걸린 효과가 다시 걸릴 때 모두.
 * 어떤 효과가 CC인지는 {@link StatusDisplay#isCrowdControl} (나쁜 효과는 따로 빼지 않으면 모두 CC)이라,
 * 앞으로 만드는 CC 효과에도 자동으로 적용된다. 카메라 모드(풀 파노라마 샷)도 CC에 걸리면 취소된다.
 * 죽었거나 이번 틱에 부활한 대상에게는 모드 상태 효과({@code touhoumod:*})가 걸리지 않는다 ({@link MotionGuard}):
 * 죽인 공격 뒤에 이어서 거는 CC가 부활한 플레이어에게 걸리지 않게. 앞으로 만드는 모드 효과에도 자동으로 적용된다.
 * CC(속박 포함)에 걸리면 점령 시도에서도 빠진다.
 * 머리 위 표시가 있는 효과(부활 보호, 기절)는 누가 가졌는지 {@link StatusMarkers}에 알린다.
 */
@Mixin(LivingEntity.class)
public abstract class StatusEffectHooksMixin {
	@Inject(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
			at = @At("HEAD"), cancellable = true)
	private void touhoumod$skipDeadOrRevived(MobEffectInstance instance, Entity source, CallbackInfoReturnable<Boolean> cir) {
		if (touhoumod$blocked(instance)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "forceAddEffect", at = @At("HEAD"), cancellable = true)
	private void touhoumod$skipDeadOrRevivedForced(MobEffectInstance instance, Entity source, CallbackInfo ci) {
		if (touhoumod$blocked(instance)) {
			ci.cancel();
		}
	}

	/** 서버에서, 모드 상태 효과를 죽었거나 이번 틱에 부활한 대상에게 걸려는 것인지, 또는 CC(속박, 눈의 슬로우 포함)를 면역인 대상에게 걸려는 것인지. */
	@Unique
	private boolean touhoumod$blocked(MobEffectInstance instance) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self.level().isClientSide() || !instance.getEffect().unwrapKey()
				.map(key -> TouhouMod.MOD_ID.equals(key.identifier().getNamespace())).orElse(false)) {
			return false;
		}
		boolean crowdControl = StatusDisplay.isCrowdControl(instance.getEffect())
				|| instance.getEffect().value() == ModEffects.BOUND.value()
				|| instance.getEffect().value() == ModEffects.SNOW_SLOW.value();
		return crowdControl ? !MotionGuard.canCrowdControl(self) : !MotionGuard.canAffect(self);
	}

	@Inject(method = "onEffectAdded", at = @At("HEAD"))
	private void touhoumod$interruptOnCrowdControl(MobEffectInstance instance, Entity source, CallbackInfo ci) {
		touhoumod$check(instance);
	}

	@Inject(method = "onEffectUpdated", at = @At("HEAD"))
	private void touhoumod$interruptOnCrowdControlRefresh(MobEffectInstance instance, boolean doRefreshAttributes,
			Entity source, CallbackInfo ci) {
		touhoumod$check(instance);
	}

	@Unique
	private void touhoumod$check(MobEffectInstance instance) {
		LivingEntity self = (LivingEntity) (Object) this;
		StatusMarkers.track(self, instance.getEffect());
		if (!self.level().isClientSide() && self.hasEffect(ModEffects.SNOW_SLOW) && MotionGuard.isImmune(self)) {
			self.removeEffect(ModEffects.SNOW_SLOW); // 슈퍼아머가 걸리면 이미 걸린 슬로우도 풀린다
		}
		if (!(self instanceof ServerPlayer player)) {
			return;
		}
		boolean crowdControl = StatusDisplay.isCrowdControl(instance.getEffect());
		boolean bound = instance.getEffect().value() == ModEffects.BOUND.value();
		if (crowdControl) {
			SkillCasts.interruptChannel(player);
			PanoramaShotSkill.cancelCameraMode(player);
		}
		if (crowdControl || bound) {
			ZoneCapture.interrupt(player); // 상대가 건 CC(속박 포함)에 걸리면 점령 시도에서 빠진다
			StalkSkill.interrupt(player); // 코이시 "당신의 뒤에 있어요"는 속박으로도 끊긴다
		}
	}
}

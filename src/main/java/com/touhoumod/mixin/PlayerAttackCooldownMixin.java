package com.touhoumod.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 플레이어의 공격은 피격 무적 시간(맞은 뒤 0.5초 동안 약한 공격을 무시하는 바닐라 규칙)을 무시하고, 새로 만들지도 않는다.
 *
 * <ul>
 *   <li>플레이어의 공격: 데미지 출처의 주인({@code source.getEntity()})이 플레이어인 모든 공격. 평타, 스킬, 궁극기,
 *       투사체 모두 (스킬은 {@code SkillTargets.hurt}가 playerAttack으로 준다). 맞는 대상이 플레이어든 몹이든 같다.</li>
 *   <li>맞기 전 무적 시간을 0으로 보고 바닐라 처리를 그대로 돌린 뒤, 무적 시간과 그 기준 데미지({@code lastHurt})를
 *       맞기 전 값으로 되돌린다. 그래서 용암, 불, 선인장, 질식 같은 환경 데미지와 몹의 공격은 바닐라 무적 시간을
 *       그대로 따르고, 플레이어의 공격이 그 무적 시간을 늘리거나 줄이지 않는다.</li>
 *   <li>부활 무적, 부활 지역 보호, 같은 팀 보호, 부활 보호 대기는 별개({@code ALLOW_DAMAGE}, isInvulnerableTo)라
 *       그대로 막힌다.</li>
 *   <li>한 번만 맞아야 하는 스킬은 무적 시간에 기대지 않고 스킬마다 대상을 직접 기록한다 (SwordWaveSkill,
 *       GroundWingSkill, Projectiles의 alreadyHit/hit 목록, 나머지는 한 번만 판정).</li>
 *   <li>여러 번 빠르게 맞을 때: 피격 소리와 피격 연출(빨갛게 번쩍임)은 대상마다
 *       {@link #FX_INTERVAL_TICKS}틱(0.1초)에 한 번까지만 낸다. 죽는 타격은 항상 낸다.
 *       화면 흔들림은 클라이언트가 0.5초에 한 번으로 줄인다 ({@code client/view/HurtShake}).</li>
 * </ul>
 */
@Mixin(LivingEntity.class)
public abstract class PlayerAttackCooldownMixin {
	/** 피격 소리, 피격 연출 최소 간격 (2틱 = 0.1초). */
	@Unique
	private static final long FX_INTERVAL_TICKS = 2L;

	@Shadow
	public int damageCooldownTime;
	@Shadow
	protected float lastHurt;

	@Unique
	private long touhoumod$lastHurtSoundTick = Long.MIN_VALUE;
	@Unique
	private long touhoumod$lastHurtEventTick = Long.MIN_VALUE;

	@WrapMethod(method = "hurtServer")
	private boolean touhoumod$ignoreCooldownForPlayers(ServerLevel level, DamageSource source, float amount,
			Operation<Boolean> original) {
		if (!touhoumod$isPlayerAttack(source)) {
			return original.call(level, source, amount);
		}
		int cooldownBefore = damageCooldownTime;
		float lastHurtBefore = lastHurt;
		damageCooldownTime = 0; // 무적 시간 무시: 바닐라가 항상 "새로 맞음"으로 처리한다
		try {
			return original.call(level, source, amount);
		} finally {
			damageCooldownTime = cooldownBefore; // 새 무적 시간을 만들지 않는다 (환경 데미지 무적 시간은 그대로)
			lastHurt = lastHurtBefore;
		}
	}

	@WrapOperation(method = "hurtServer", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/LivingEntity;playHurtSound(Lnet/minecraft/world/damagesource/DamageSource;)V"))
	private void touhoumod$throttleHurtSound(LivingEntity self, DamageSource source, Operation<Void> original) {
		long now = self.level().getGameTime();
		if (touhoumod$tooSoon(now, touhoumod$lastHurtSoundTick)) {
			return;
		}
		touhoumod$lastHurtSoundTick = now;
		original.call(self, source);
	}

	@WrapOperation(method = "hurtServer", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;broadcastDamageEvent(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;)V"))
	private void touhoumod$throttleHurtFlash(ServerLevel level, Entity entity, DamageSource source,
			Operation<Void> original) {
		long now = level.getGameTime();
		LivingEntity self = (LivingEntity) (Object) this;
		if (!self.isDeadOrDying() && touhoumod$tooSoon(now, touhoumod$lastHurtEventTick)) {
			return;
		}
		touhoumod$lastHurtEventTick = now;
		original.call(level, entity, source);
	}

	/** 마지막으로 낸 뒤 아직 간격이 안 지났는지 (처음이거나 시간이 되돌아갔으면 false). */
	@Unique
	private static boolean touhoumod$tooSoon(long now, long last) {
		return last != Long.MIN_VALUE && now >= last && now - last < FX_INTERVAL_TICKS;
	}

	@Unique
	private static boolean touhoumod$isPlayerAttack(DamageSource source) {
		return source.getEntity() instanceof Player;
	}
}

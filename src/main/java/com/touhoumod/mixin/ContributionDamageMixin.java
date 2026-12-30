package com.touhoumod.mixin;

import com.touhoumod.ffa.FfaScores;
import com.touhoumod.contribution.Contributions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 데미지 기여도: 플레이어가 맞기 전후의 체력(흡수 체력 포함)을 비교해 실제로 줄어든 양만 센다.
 * 방어구로 줄어든 만큼, 남은 체력보다 큰 막타의 넘치는 부분은 빠진다. 점수 판정은 {@link Contributions#onDamageDealt}.
 * (Player가 LivingEntity의 actuallyHurt를 덮어쓰므로 Player에 붙인다.)
 */
@Mixin(Player.class)
public abstract class ContributionDamageMixin {
	@Unique
	private float touhoumod$healthBeforeHurt;

	@Inject(method = "actuallyHurt", at = @At("HEAD"))
	private void touhoumod$rememberHealth(ServerLevel level, DamageSource source, float amount, CallbackInfo ci) {
		touhoumod$healthBeforeHurt = touhoumod$effectiveHealth();
	}

	@Inject(method = "actuallyHurt", at = @At("RETURN"))
	private void touhoumod$creditDamage(ServerLevel level, DamageSource source, float amount, CallbackInfo ci) {
		if ((Object) this instanceof ServerPlayer victim && source.getEntity() instanceof ServerPlayer attacker) {
			float dealt = touhoumod$healthBeforeHurt - touhoumod$effectiveHealth();
			if (dealt > 0f) {
				Contributions.onDamageDealt(attacker, victim, dealt);
				FfaScores.onDamageDealt(attacker, victim, dealt); // 개인전 동점 비교용
			}
		}
	}

	@Unique
	private float touhoumod$effectiveHealth() {
		Player self = (Player) (Object) this;
		return Math.max(0f, self.getHealth()) + self.getAbsorptionAmount();
	}
}

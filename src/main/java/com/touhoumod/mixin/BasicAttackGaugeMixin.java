package com.touhoumod.mixin;

import com.touhoumod.combat.BasicAttacks;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 평타 규칙({@link BasicAttacks})이 적용되는 플레이어는 아이템 교체, 버리기, 우클릭, 블록 캐기로 공격 게이지가 초기화되지 않는다.
 * 손에 든 아이템이 올라오는 모션(itemSwapTicker)은 그대로 둔다.
 * 실제로 휘두를 때는 이 메서드가 아니라 resetOnlyAttackStrengthTicker로 초기화한다 (바닐라 {@code onAttack}, {@link BasicAttacks#spendGauge}).
 */
@Mixin(Player.class)
public abstract class BasicAttackGaugeMixin {
	@Inject(method = "resetAttackStrengthTicker", at = @At("HEAD"), cancellable = true)
	private void touhoumod$keepGauge(CallbackInfo ci) {
		if (BasicAttacks.applies((Player) (Object) this)) {
			((AttackGaugeAccessor) this).touhoumod$setItemSwapTicks(0);
			ci.cancel();
		}
	}
}

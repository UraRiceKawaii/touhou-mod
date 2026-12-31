package com.touhoumod.mixin;

import com.touhoumod.character.CharacterManager;
import com.touhoumod.effect.ModEffects;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 공중에서 앞으로 나아가는 가속(방향키 입력)에 캐릭터 이동속도 배율을 곱한다.
 * 바닐라는 땅 위 이동에만 이동속도 속성이 적용되고, 공중 가속은 고정값(걷기 0.02, 달리기 0.026)이다.
 * 띄워짐, 눈처럼 공중 이동을 늦추는 효과도 여기서 곱한다 ({@link ModEffects#airSpeedMultiplier}).
 * 크리에이티브 비행은 건드리지 않는다. 캐릭터가 없으면 배율 1이라 바닐라 그대로다.
 * 플레이어 이동은 클라이언트에서 계산되므로 클라이언트, 서버 양쪽에 적용된다.
 * 스킬 이동(돌진 등)은 속도를 직접 정하므로 영향받지 않는다.
 */
@Mixin(Player.class)
public abstract class CharacterAirSpeedMixin {
	@Inject(method = "getFlyingSpeed", at = @At("RETURN"), cancellable = true)
	private void touhoumod$scaleAirAcceleration(CallbackInfoReturnable<Float> cir) {
		Player player = (Player) (Object) this;
		if (player.getAbilities().flying) {
			return;
		}
		double multiplier = CharacterManager.speedMultiplier(player) * ModEffects.airSpeedMultiplier(player);
		if (multiplier != 1.0) {
			cir.setReturnValue((float) (cir.getReturnValueF() * multiplier));
		}
	}
}

package com.touhoumod.mixin;

import com.touhoumod.item.SkillItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerMixin {
	/**
	 * 플레이어의 낙하 데미지를 막는다. 높이, 게임 규칙과 상관없이 항상 적용된다.
	 * (뾰족한 점적석 위로 떨어질 때도 낙하 판정이라 함께 막힌다.) 다른 데미지는 그대로 받는다.
	 */
	@Inject(method = "causeFallDamage", at = @At("HEAD"), cancellable = true)
	private void touhoumod$noFallDamage(double fallDistance, float multiplier, DamageSource source,
			CallbackInfoReturnable<Boolean> cir) {
		cir.setReturnValue(false);
	}

	/**
	 * 스킬 아이템을 든 손으로 엔티티를 우클릭하면 엔티티 상호작용을 건너뛴다 (클라이언트, 서버 모두).
	 * - 아이템 액자, 알레이 등에 스킬 아이템이 들어가지 않는다.
	 * - 상호작용 결과가 PASS이므로 바닐라 클라이언트가 이어서 아이템 우클릭(스킬)을 실행한다.
	 */
	@Inject(method = "interactOn", at = @At("HEAD"), cancellable = true)
	private void touhoumod$skillItemSkipsEntityInteraction(Entity entity, InteractionHand hand, Vec3 location,
			CallbackInfoReturnable<InteractionResult> cir) {
		if (SkillItem.isSkillItem(((Player) (Object) this).getItemInHand(hand))) {
			cir.setReturnValue(InteractionResult.PASS);
		}
	}
}

package com.touhoumod.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.touhoumod.combat.BasicAttacks;
import com.touhoumod.skill.hoshino.HoshinoModes;
import com.touhoumod.skill.tenshi.TenshiWeather;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.component.SwingAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 평타 규칙({@link BasicAttacks})의 서버 검사. 클라이언트는 휘두를 때마다 (맞혔으면 공격 패킷) → 휘두르기 패킷 순서로 보낸다.
 * 게이지가 덜 찬 공격과 휘두르기는 데미지, 넉백, 부가 효과, 다른 플레이어에게 보이는 모션 없이 버리고, 게이지도 건드리지 않는다.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class BasicAttackServerMixin {
	@Shadow
	public ServerPlayer player;

	/** 받아들인 공격의 휘두르기 패킷을 기다리는 중 (게이지는 공격할 때 이미 썼다). */
	@Unique
	private boolean touhoumod$awaitingPunch;

	@WrapOperation(method = "handleAttack", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerPlayer;attack(Lnet/minecraft/world/entity/Entity;)V"))
	private void touhoumod$requireFullGauge(ServerPlayer attacker, Entity target, Operation<Void> original) {
		if (!BasicAttacks.applies(attacker)) {
			original.call(attacker, target);
			return;
		}
		if (!BasicAttacks.canSwing(attacker, BasicAttacks.SERVER_GRACE_TICKS)) {
			return;
		}
		BasicAttacks.fillGauge(attacker);
		HoshinoModes.basicAttack(attacker, target, // 호시노: 방패 타격의 기절, 텐시: 날씨 효과
				() -> TenshiWeather.basicAttack(attacker, target, () -> original.call(attacker, target)));
		BasicAttacks.spendGauge(attacker); // 같은 팀이라 막힌 공격도 휘두른 것이다
		touhoumod$awaitingPunch = true;
	}

	@Inject(method = "handlePunch", cancellable = true, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
			target = "Lnet/minecraft/server/level/ServerPlayer;resetLastActionTime()V"))
	private void touhoumod$ignoreUnchargedPunch(ServerboundPunchPacket packet, CallbackInfo ci) {
		boolean followsAttack = touhoumod$awaitingPunch;
		touhoumod$awaitingPunch = false;
		if (followsAttack || !BasicAttacks.applies(player)) {
			return;
		}
		if (BasicAttacks.canSwing(player, BasicAttacks.SERVER_GRACE_TICKS)) {
			BasicAttacks.spendGauge(player); // 빗나간 평타
		} else {
			ci.cancel();
		}
	}

	/** 호시노의 방패 타격은 다른 플레이어에게도 왼손을 휘두르는 모습으로 보인다. */
	@WrapOperation(method = "handlePunch", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerPlayer;swing(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/component/SwingAnimation;Z)Z"))
	private boolean touhoumod$swingShield(ServerPlayer self, InteractionHand hand, SwingAnimation animation,
			boolean toSelf, Operation<Boolean> original) {
		return original.call(self, HoshinoModes.swingHand(self, hand), animation, toSelf);
	}
}

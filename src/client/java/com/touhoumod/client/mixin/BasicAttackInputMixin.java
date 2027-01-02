package com.touhoumod.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.touhoumod.client.breakthrough.BreakthroughClient;
import com.touhoumod.client.drive.DriveClient;
import com.touhoumod.client.scope.ScopeClient;
import com.touhoumod.client.SidearmInput;
import com.touhoumod.combat.BasicAttacks;
import com.touhoumod.skill.hoshino.HoshinoModes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 평타 규칙({@link BasicAttacks})의 좌클릭 처리.
 *
 * <ul>
 *   <li>게이지가 덜 찼으면 좌클릭을 무시한다. 다 찼으면 휘두르고, 무엇을 쳤든(빗나감, 블록, 같은 팀 포함) 게이지를 쓴다.</li>
 *   <li>누르고 있으면 게이지가 찰 때마다 다시 휘두른다.</li>
 *   <li>블록은 누르고 있는 동안 그대로 캐지지만, 매 틱 나오는 캐기 모션은 없다. 땅을 보고 연타해도 평타처럼 보이지 않는다.</li>
 * </ul>
 */
@Mixin(Minecraft.class)
public abstract class BasicAttackInputMixin {
	/** 빗나간 뒤 바닐라가 좌클릭을 막는 틱 수. 이보다 큰 값은 화면을 닫은 직후의 클릭을 막는 용도라 건드리지 않는다. */
	@Unique
	private static final int TOUHOUMOD$MISS_DELAY = 10;

	@Shadow
	public LocalPlayer player;
	@Shadow
	protected int missTime;
	@Shadow
	@Final
	public Options options;

	@Shadow
	private boolean startAttack() {
		throw new AssertionError();
	}

	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void touhoumod$requireFullGauge(CallbackInfoReturnable<Boolean> cir) {
		if (player == null || !BasicAttacks.applies(player)) {
			return;
		}
		if (ScopeClient.holding(player)) { // 조준경이 있는 총을 누르는 중: 평타 대신 조준한 곳으로 발사
			if (missTime <= TOUHOUMOD$MISS_DELAY) {
				ScopeClient.fire(player);
			}
			cir.setReturnValue(false);
			return;
		}
		if (SidearmInput.active(player)) { // 호시노 공격모드: 평타 대신 보조권총 (화면을 닫은 직후의 클릭은 무시)
			if (missTime <= TOUHOUMOD$MISS_DELAY) {
				SidearmInput.fire(player);
			}
			cir.setReturnValue(false);
			return;
		}
		if (SidearmInput.noBasicAttack(player)) { // 좌클릭할 수 없는 아이템: 모션도 없음
			cir.setReturnValue(false);
			return;
		}
		if (!BasicAttacks.canSwing(player, 0)) {
			cir.setReturnValue(false);
		} else if (missTime <= TOUHOUMOD$MISS_DELAY) {
			missTime = 0; // 간격은 게이지가 정한다
		}
	}

	/** 샷건을 누르고 있는 동안의 좌클릭: 바닐라는 아이템을 쓰는 동안의 클릭을 버리므로 먼저 처리한다. */
	@Inject(method = "handleKeybinds", at = @At("HEAD"))
	private void touhoumod$attackWhileHoldingGun(CallbackInfo ci) {
		if (BreakthroughClient.active()) { // 집중 돌파 중: 좌클릭은 버리고, 우클릭은 착륙 지점을 고정한다
			while (options.keyAttack.consumeClick()) {
			}
			while (options.keyUse.consumeClick()) {
				BreakthroughClient.requestFix();
			}
			return;
		}
		if (player != null && DriveClient.driving()) { // 휠체어 주행 중: 좌클릭은 버리고, 우클릭은 주행을 끝낸다
			while (options.keyAttack.consumeClick()) {
			}
			while (options.keyUse.consumeClick()) {
				DriveClient.requestEnd();
			}
			return;
		}
		if (player == null || !player.isUsingItem() || !BasicAttacks.applies(player)
				|| !SidearmInput.active(player) && !SidearmInput.canBashWhileHolding(player)
				&& !ScopeClient.holding(player)) {
			return;
		}
		while (options.keyAttack.consumeClick()) {
			startAttack();
		}
	}

	/** 우클릭을 누른 채로 있을 때 바닐라가 되풀이하는 사용 (두 번째 호출). 새로 눌러야 하는 궁극기는 건너뛴다. */
	@WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE", ordinal = 1,
			target = "Lnet/minecraft/client/Minecraft;startUseItem()V"))
	private void touhoumod$needFreshPress(Minecraft self, Operation<Void> original) {
		if (!SidearmInput.needsFreshPress(player.getMainHandItem()) && !DriveClient.driving()
				&& !BreakthroughClient.active()) {
			original.call(self);
		}
	}

	@Inject(method = "startAttack", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/player/LocalPlayer;swing(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/component/SwingAnimation;Z)Z"))
	private void touhoumod$spendGauge(CallbackInfoReturnable<Boolean> cir) {
		if (BasicAttacks.applies(player)) {
			BasicAttacks.spendGauge(player);
		}
	}

	/** 호시노의 방패 타격은 방패를 든 왼손을 휘두른다. */
	@WrapOperation(method = "startAttack", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/player/LocalPlayer;swing(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/component/SwingAnimation;Z)Z"))
	private boolean touhoumod$swingShield(LocalPlayer self, InteractionHand hand, SwingAnimation animation,
			boolean toSelf, Operation<Boolean> original) {
		return original.call(self, HoshinoModes.swingHand(self, hand), animation, toSelf);
	}

	@Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
	private void touhoumod$swingWhileHeld(boolean down, CallbackInfo ci) {
		if (down && player != null && (DriveClient.driving() || ScopeClient.holding(player))) {
			ci.cancel(); // 조준 중에는 누를 때마다 한 발, 주행 중에는 아무 일도 없음
			return;
		}
		if (down && player != null && BasicAttacks.applies(player)
				&& (SidearmInput.active(player) || SidearmInput.noBasicAttack(player))) {
			ci.cancel(); // 누르고 있어도 권총은 한 발만, 좌클릭할 수 없는 아이템은 아무 일도 없음
			return;
		}
		if (down && player != null && !player.isUsingItem() && BasicAttacks.applies(player)
				&& BasicAttacks.canSwing(player, 0) && startAttack()) {
			ci.cancel(); // 블록이 바로 부서졌으면 바닐라처럼 이번 틱에는 더 캐지 않는다
		}
	}

	@WrapOperation(method = "continueAttack", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/player/LocalPlayer;swing(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/component/SwingAnimation;Z)Z"))
	private boolean touhoumod$noMiningSwing(LocalPlayer self, InteractionHand hand, SwingAnimation animation,
			boolean toSelf, Operation<Boolean> original) {
		return !BasicAttacks.applies(self) && original.call(self, hand, animation, toSelf);
	}

	@WrapOperation(method = "continueAttack", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;send(Lnet/minecraft/network/protocol/Packet;)V"))
	private void touhoumod$noMiningPunch(ClientPacketListener connection, Packet<?> packet, Operation<Void> original) {
		if (!BasicAttacks.applies(player)) {
			original.call(connection, packet);
		}
	}
}

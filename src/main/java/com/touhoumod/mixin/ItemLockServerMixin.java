package com.touhoumod.mixin;

import com.touhoumod.effect.ItemLocks;
import com.touhoumod.item.FixedOffhandItem;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 아이템 잠금({@link ItemLocks}) 중에는 핫바 칸 바꾸기와 손 바꾸기(F)를 서버에서 무시한다.
 * 칸 바꾸기를 무시하면 지금 칸을 클라이언트에 다시 알려 화면과 맞춘다. (보통은 클라이언트가 먼저 막는다.)
 * 메인 스레드로 넘어온 뒤(ensureRunningOnSameThread 다음)에 검사한다.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ItemLockServerMixin {
	@Shadow
	public ServerPlayer player;

	@Inject(method = "handleSetCarriedItem", cancellable = true, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
			target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V"))
	private void touhoumod$lockHeldSlot(ServerboundSetCarriedItemPacket packet, CallbackInfo ci) {
		if (ItemLocks.isLocked(player)) {
			ci.cancel();
			player.connection.send(new ClientboundSetHeldSlotPacket(player.getInventory().getSelectedSlot()));
		}
	}

	@Inject(method = "handlePlayerAction", cancellable = true, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
			target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V"))
	private void touhoumod$lockOffhandSwap(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
		if (packet.getAction() == ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND
				&& (ItemLocks.isLocked(player) || FixedOffhandItem.isHolding(player))) {
			ci.cancel();
		}
	}
}

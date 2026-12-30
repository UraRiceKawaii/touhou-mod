package com.touhoumod.client.mixin;

import com.touhoumod.effect.ItemLocks;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 아이템 잠금({@link ItemLocks}) 중에는 클라이언트에서 핫바 칸이 바뀌지 않게 한다 (마우스 휠, 숫자키).
 * 서버도 따로 막는다 ({@code ItemLockServerMixin}). 서버가 칸을 바꿀 때는 잠금을 걸기 전에 바꾸므로 막히지 않는다.
 */
@Mixin(Inventory.class)
public abstract class InventoryLockMixin {
	@Shadow
	@Final
	public Player player;

	@Shadow
	public abstract int getSelectedSlot();

	@Inject(method = "setSelectedSlot", at = @At("HEAD"), cancellable = true)
	private void touhoumod$lockSelectedSlot(int slot, CallbackInfo ci) {
		if (player.level().isClientSide() && slot != getSelectedSlot() && ItemLocks.isLocked(player)) {
			ci.cancel();
		}
	}
}

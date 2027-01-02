package com.touhoumod.client.mixin;

import com.touhoumod.client.fx.KeystoneAim;
import com.touhoumod.item.SkillItem;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Q키 버리기를 클라이언트에서도 막아, 아이템이 잠깐 사라졌다 돌아오는 현상을 없앤다.
 * 우클릭을 뗄 때는 떼었다는 패킷보다 먼저 요석의 조준을 보낸다 ({@link KeystoneAim}).
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
	@Inject(method = "dropItem", at = @At("HEAD"), cancellable = true)
	private void touhoumod$preventSkillItemDrop(LocalPlayer player, boolean all, CallbackInfo ci) {
		if (SkillItem.isSkillItem(player.getInventory().getSelectedItem())) {
			ci.cancel();
		}
	}

	@Inject(method = "releaseUsingItem", at = @At("HEAD"))
	private void touhoumod$sendKeystoneAim(Player player, CallbackInfo ci) {
		KeystoneAim.release();
	}
}

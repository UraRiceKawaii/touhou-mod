package com.touhoumod.mixin;

import com.touhoumod.item.SkillItem;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Q키로 손에 든 스킬 아이템을 버리는 것을 서버에서 막는다. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
	@Inject(method = "drop(Z)V", at = @At("HEAD"), cancellable = true)
	private void touhoumod$preventSkillItemDrop(boolean all, CallbackInfo ci) {
		ServerPlayer self = (ServerPlayer) (Object) this;
		if (SkillItem.isSkillItem(self.getInventory().getSelectedItem())) {
			ci.cancel();
			self.containerMenu.sendAllDataToRemote(); // 혹시 클라이언트가 먼저 지웠다면 되돌린다
		}
	}
}

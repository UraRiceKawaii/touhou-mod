package com.touhoumod.mixin;

import com.touhoumod.item.SkillItemProtection;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 인벤토리 클릭으로 스킬 아이템을 상자에 넣거나 버리는 것을 막는다. */
@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuMixin {
	@Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
	private void touhoumod$protectSkillItems(int slotId, int button, ContainerInput input, Player player, CallbackInfo ci) {
		if (SkillItemProtection.shouldBlockClick((AbstractContainerMenu) (Object) this, slotId, button, input, player)) {
			ci.cancel();
		}
	}
}

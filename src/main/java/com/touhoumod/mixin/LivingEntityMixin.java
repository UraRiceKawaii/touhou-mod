package com.touhoumod.mixin;

import com.touhoumod.item.SkillItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 최종 안전장치: 플레이어가 어떤 경로로든 스킬 아이템을 떨어뜨리게 되면 바닥에 생기지 않고 사라진다.
 * (사망 시 드롭, 인벤토리가 꽉 찬 채 창을 닫을 때 등) 스킬 아이템은 리스폰이나 캐릭터 선택 때 다시 지급된다.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	@Inject(method = "createItemStackToDrop", at = @At("HEAD"), cancellable = true)
	private void touhoumod$vanishSkillItems(ItemStack stack, boolean randomly, boolean thrownFromHand,
			CallbackInfoReturnable<ItemEntity> cir) {
		if ((Object) this instanceof Player && SkillItem.isSkillItem(stack)) {
			cir.setReturnValue(null);
		}
	}
}

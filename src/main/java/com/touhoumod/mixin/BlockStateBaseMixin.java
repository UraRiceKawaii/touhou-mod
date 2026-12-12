package com.touhoumod.mixin;

import com.touhoumod.item.SkillItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 스킬 아이템을 든 채 블록을 우클릭하면 빈손처럼 처리한다.
 * 장식용 항아리, 선반처럼 손에 든 아이템을 집어넣는 블록에 들어가지 않게 하기 위함이다.
 * (문 열기, 상자 열기 같은 빈손 상호작용은 그대로 동작하고, 아니면 스킬이 발동된다.)
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
	@Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
	private void touhoumod$treatSkillItemAsEmptyHand(ItemStack stack, Level level, Player player, InteractionHand hand,
			BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
		if (SkillItem.isSkillItem(stack)) {
			cir.setReturnValue(InteractionResult.TRY_WITH_EMPTY_HAND);
		}
	}
}

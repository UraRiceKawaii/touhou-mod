package com.touhoumod.item;

import com.touhoumod.ffa.FfaTools;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/**
 * "개인전 범위 지정" 아이템 (관리자). 블록을 우클릭하면 첫 번째 꼭짓점, 다음 우클릭은 두 번째 꼭짓점, 그다음은 다시
 * 첫 번째 … ({@link FfaTools#setCorner}).
 */
public class FfaSetupItem extends Item {
	public FfaSetupItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (context.getPlayer() instanceof ServerPlayer player) {
			FfaTools.setCorner(player, context.getClickedPos(), 0);
		}
		return InteractionResult.SUCCESS;
	}
}

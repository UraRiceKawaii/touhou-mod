package com.touhoumod.item;

import com.touhoumod.ffa.FfaPoint;
import com.touhoumod.ffa.FfaTools;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/**
 * "개인전 거점" / "개인전 부활 지점" 설치 아이템 (관리자). 블록을 우클릭하면 그 위에 설치하고, 웅크리고 우클릭하면
 * 가장 가까운 것을 지운다 ({@link FfaTools#place}, {@link FfaTools#removeNearest}). 블록은 놓지 않고 위치만 저장한다.
 */
public class FfaPlaceItem extends Item {
	private final FfaPoint.Kind kind;

	public FfaPlaceItem(Properties properties, FfaPoint.Kind kind) {
		super(properties);
		this.kind = kind;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (context.getPlayer() instanceof ServerPlayer player) {
			if (player.isShiftKeyDown()) {
				FfaTools.removeNearest(player, kind, context.getClickedPos().above());
			} else {
				FfaTools.place(player, kind, context.getClickedPos().above());
			}
		}
		return InteractionResult.SUCCESS;
	}
}

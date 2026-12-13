package com.touhoumod.item;

import com.touhoumod.zone.ZoneMessages;
import com.touhoumod.zone.Zones;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** 점령지 설치 아이템. 바닥 블록을 우클릭하면 그 블록을 중심으로 점령지가 바로 설치된다. */
public class ZonePlaceItem extends Item {
	public ZonePlaceItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (context.getLevel() instanceof ServerLevel level) {
			Zones.CreateResult result = Zones.create(level, context.getClickedPos());
			Player player = context.getPlayer();
			if (player != null) {
				player.sendSystemMessage(ZoneMessages.createResult(result, context.getClickedPos()));
			}
		}
		return InteractionResult.SUCCESS;
	}
}

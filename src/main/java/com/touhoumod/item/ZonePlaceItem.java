package com.touhoumod.item;

import com.touhoumod.zone.ZoneMessages;
import com.touhoumod.zone.ZoneType;
import com.touhoumod.zone.Zones;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/**
 * 점령지 설치 아이템. 바닥 블록을 우클릭하면 그 블록을 중심으로 점령지가 바로 설치된다.
 * 종류({@link ZoneType})마다 아이템이 따로 있다 (점령지 설치 / 작은 점령지 설치).
 */
public class ZonePlaceItem extends Item {
	private final ZoneType type;

	public ZonePlaceItem(Properties properties, ZoneType type) {
		super(properties);
		this.type = type;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (context.getLevel() instanceof ServerLevel level) {
			Zones.CreateResult result = Zones.create(level, context.getClickedPos(), type);
			Player player = context.getPlayer();
			if (player != null) {
				player.sendSystemMessage(ZoneMessages.createResult(result, context.getClickedPos()));
			}
		}
		return InteractionResult.SUCCESS;
	}
}

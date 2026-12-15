package com.touhoumod.item;

import com.touhoumod.map.MapRequests;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/**
 * 맵 설치 아이템 (크리에이티브 탭). 바닥 블록을 우클릭하면 그 블록을 맵 중심(맵 좌표 0, 0)으로, 그 블록 높이를 1층 바닥으로
 * 맵을 짓는다. 처음 우클릭하면 확인 메시지가 뜨고, 10초 안에 같은 블록을 한 번 더 우클릭하면 진행한다.
 * 기존 점령지와 부활 포인트는 모두 지우고 맵의 것으로 새로 설치한다. 게임 중에는 쓸 수 없다.
 */
public class MapPlaceItem extends Item {
	private final int mapId;

	public MapPlaceItem(Properties properties, int mapId) {
		super(properties);
		this.mapId = mapId;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (context.getPlayer() instanceof ServerPlayer player) {
			BlockPos center = context.getClickedPos();
			MapRequests.request(player, mapId, center.getX(), center.getY(), center.getZ(),
					"message.touhoumod.map.confirm_item");
		}
		return InteractionResult.SUCCESS;
	}
}

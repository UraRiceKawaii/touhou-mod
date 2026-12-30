package com.touhoumod.item;

import com.touhoumod.ffa.FfaParticipants;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/**
 * "개인전 참가" 아이템. 우클릭하면 개인전에 참가한다 ({@link FfaParticipants#join}).
 * 이미 참가 중이면 그렇다고 알린다 (나가기는 /touhou ffa leave).
 */
public class FfaJoinItem extends Item {
	public FfaJoinItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer serverPlayer) {
			FfaParticipants.join(serverPlayer);
		}
		return InteractionResult.SUCCESS;
	}
}

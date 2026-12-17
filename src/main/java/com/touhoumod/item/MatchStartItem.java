package com.touhoumod.item;

import com.touhoumod.match.Match;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** 게임 시작 아이템. 우클릭하면 점령전 게임이 시작된다 (/touhou match start와 같음). */
public class MatchStartItem extends Item {
	public MatchStartItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer serverPlayer) {
			// 시작하지 못하면 이유(이미 게임 중, 부활 포인트가 없는 팀 등)를 채팅으로 알린다
			for (Component problem : Match.start(serverPlayer.level().getServer())) {
				serverPlayer.sendSystemMessage(problem.copy().withStyle(ChatFormatting.RED));
			}
		}
		return InteractionResult.SUCCESS;
	}
}

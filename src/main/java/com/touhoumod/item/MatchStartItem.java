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
		if (player instanceof ServerPlayer serverPlayer && !Match.start(serverPlayer.level().getServer())) {
			serverPlayer.sendSystemMessage(
					Component.translatable("message.touhoumod.match.already_running").withStyle(ChatFormatting.RED));
		}
		return InteractionResult.SUCCESS;
	}
}

package com.touhoumod.item;

import com.touhoumod.race.Race;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** "레이싱 참가" 아이템. 우클릭하면 다음 레이싱에 참가한다 (/touhou race join과 같음, 나가기는 /touhou race leave). */
public class RaceJoinItem extends Item {
	public RaceJoinItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer serverPlayer) {
			Component problem = Race.join(serverPlayer);
			if (problem != null) {
				serverPlayer.sendSystemMessage(problem.copy().withStyle(ChatFormatting.RED));
			}
		}
		return InteractionResult.SUCCESS;
	}
}

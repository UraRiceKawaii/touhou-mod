package com.touhoumod.item;

import com.touhoumod.ffa.FfaArenas;
import com.touhoumod.race.Race;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** "레이싱 시작" 아이템 (관리자). 우클릭하면 참가한 사람들로 레이싱을 시작한다 (/touhou race start와 같음). */
public class RaceStartItem extends Item {
	public RaceStartItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer serverPlayer) {
			Component problem = FfaArenas.isAdmin(serverPlayer) ? Race.start(serverPlayer.level().getServer())
					: Component.translatable("message.touhoumod.race.admin_only");
			if (problem != null) {
				serverPlayer.sendSystemMessage(problem.copy().withStyle(ChatFormatting.RED));
			}
		}
		return InteractionResult.SUCCESS;
	}
}

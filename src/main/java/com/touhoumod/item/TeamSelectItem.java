package com.touhoumod.item;

import com.touhoumod.team.Teams;
import com.touhoumod.team.ZoneTeam;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** 팀 선택 아이템. 우클릭하면 그 팀에 들어간다. */
public class TeamSelectItem extends Item {
	private final ZoneTeam team;

	public TeamSelectItem(Properties properties, ZoneTeam team) {
		super(properties);
		this.team = team;
	}

	public ZoneTeam team() {
		return team;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer serverPlayer) {
			Teams.join(serverPlayer, team);
		}
		return InteractionResult.SUCCESS;
	}
}

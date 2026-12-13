package com.touhoumod.item;

import com.touhoumod.respawn.SpawnPoint;
import com.touhoumod.respawn.SpawnPoints;
import com.touhoumod.team.ZoneTeam;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

/**
 * 팀 부활 포인트 설치 아이템. 블록을 우클릭하면 그 블록 위에 설치되고,
 * 설치할 때 바라보던 방향이 부활했을 때 바라보는 방향이 된다. 그 팀의 기존 포인트는 바뀐다.
 */
public class SpawnPointItem extends Item {
	private final ZoneTeam team;

	public SpawnPointItem(Properties properties, ZoneTeam team) {
		super(properties);
		this.team = team;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (!(context.getPlayer() instanceof ServerPlayer player)) {
			return InteractionResult.SUCCESS;
		}
		BlockPos above = context.getClickedPos().above();
		Vec3 pos = new Vec3(above.getX() + 0.5, above.getY(), above.getZ() + 0.5);
		SpawnPoints.set(player.level().getServer(), team,
				new SpawnPoint(player.level().dimension(), pos, player.getYRot()));
		player.sendSystemMessage(Component.translatable("message.touhoumod.spawn.set", team.displayName(),
				above.getX(), above.getY(), above.getZ()));
		return InteractionResult.SUCCESS;
	}
}

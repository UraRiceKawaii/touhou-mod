package com.touhoumod.item;

import com.touhoumod.respawn.SpawnPoint;
import com.touhoumod.respawn.SpawnPoints;
import com.touhoumod.team.ZoneTeam;
import com.touhoumod.util.SafeSpots;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/**
 * 팀 부활 포인트 설치 아이템. 블록을 우클릭하면 그 블록 기준으로 부활 구역(발코니)을 짓고 부활 포인트를 설치한다.
 * 23×23 높이 6 단상(벽 없음, 아래는 꽉 채움)이 클릭한 블록 위에 서고, 부활 포인트는 바라보던 방향(동서남북)을 본다.
 * 설치한 사람은 단상 위로 옮겨진다.
 * 부활 포인트는 바닥 한가운데에서 열린 면을 바라본다. 그 팀의 기존 포인트는 원래 블록으로 되돌리고 바뀐다.
 */
public class SpawnPointItem extends Item {
	private final ZoneTeam team;

	/** 한 번 설치한 뒤 다시 쓸 수 있을 때까지 (틱). */
	private static final int USE_COOLDOWN_TICKS = 20;

	public SpawnPointItem(Properties properties, ZoneTeam team) {
		super(properties);
		this.team = team;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (!(context.getPlayer() instanceof ServerPlayer player)) {
			return InteractionResult.SUCCESS;
		}
		SpawnPoint point = SpawnPoint.balcony(player.level().dimension(), context.getClickedPos(), player.getYRot());
		SpawnPoints.set(player.level().getServer(), team, point);
		SafeSpots.moveTo(player, player.level(), point.pos());
		// 우클릭을 누르고 있으면 방금 지은 단상을 다시 클릭해 6칸 위에 또 짓게 되므로 잠시 막는다.
		player.getCooldowns().addCooldown(context.getItemInHand(), USE_COOLDOWN_TICKS);
		BlockPos at = BlockPos.containing(point.pos());
		player.sendSystemMessage(Component.translatable("message.touhoumod.spawn.set", team.displayName(),
				at.getX(), at.getY(), at.getZ()));
		return InteractionResult.SUCCESS;
	}
}

package com.touhoumod.item;

import com.touhoumod.ffa.FfaArenas;
import com.touhoumod.map.MapRequests;
import com.touhoumod.map.RaceMaps;
import com.touhoumod.util.SafeSpots;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * "레이싱 맵 설치" 아이템 (관리자). 바닥 블록을 우클릭하면 그 블록이 출발선 가운데가 되게 레이싱 맵을 짓는다
 * (/touhou race map create와 같음). {@link MapPlaceItem}처럼 10초 안에 같은 블록을 한 번 더 우클릭해야 짓는다.
 */
public class RaceMapItem extends Item {
	/** 확인을 기다리는 요청: 누른 블록과 끝나는 게임 시간. */
	private record Pending(GlobalPos start, long expires) {
	}

	private static final Map<UUID, Pending> PENDING = new HashMap<>();

	public RaceMapItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (context.getPlayer() instanceof ServerPlayer player) {
			if (FfaArenas.isAdmin(player)) {
				request(player, context.getClickedPos());
			} else {
				tell(player, Component.translatable("message.touhoumod.race.admin_only"), ChatFormatting.RED);
			}
		}
		return InteractionResult.SUCCESS;
	}

	private static void request(ServerPlayer player, BlockPos start) {
		GlobalPos here = GlobalPos.of(player.level().dimension(), start);
		long now = player.level().getGameTime();
		Pending pending = PENDING.remove(player.getUUID());
		if (pending == null || now > pending.expires() || !pending.start().equals(here)) {
			PENDING.put(player.getUUID(), new Pending(here, now + MapRequests.CONFIRM_TICKS));
			tell(player, Component.translatable("message.touhoumod.race.map_confirm", start.getX(), start.getY(),
					start.getZ()), ChatFormatting.GOLD);
			if (RaceMaps.site(player.level().getServer()).isPresent()) {
				tell(player, Component.translatable("message.touhoumod.race.map_confirm_replace"), ChatFormatting.GOLD);
			}
			tell(player, Component.translatable("message.touhoumod.map.confirm_item", MapRequests.CONFIRM_TICKS / 20),
					ChatFormatting.YELLOW);
			return;
		}
		RaceMaps.Result result = RaceMaps.create(player.level(), start);
		if (result.problem() != null) {
			tell(player, result.problem(), ChatFormatting.RED);
			return;
		}
		SafeSpots.moveTo(player, result.level(), result.arrival());
		tell(player, Component.translatable("message.touhoumod.race.map_built", result.changedBlocks()),
				ChatFormatting.GREEN);
	}

	private static void tell(ServerPlayer player, Component message, ChatFormatting color) {
		player.sendSystemMessage(message.copy().withStyle(color));
	}
}

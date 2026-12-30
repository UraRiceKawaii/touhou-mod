package com.touhoumod.effect;

import com.touhoumod.team.Relations;
import com.touhoumod.network.TeamEffectsPayload;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 탭 목록용: 아군({@link Relations#isAlly}) 플레이어가 받고 있는 효과를 {@link #INTERVAL_TICKS}마다 확인해, 바뀌었으면 보낸다.
 * 적의 효과는 보내지 않는다. 개인전에서는 자기 자신 것만, 참가 중이 아니면 빈 목록. (내 버프창은 마크가 보내 주는 내 효과로 그린다.)
 */
public final class TeamEffectSync {
	/** 확인 간격 (틱). */
	private static final int INTERVAL_TICKS = 10;

	private static final Map<UUID, TeamEffectsPayload> LAST_SENT = new HashMap<>();

	private TeamEffectSync() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(TeamEffectSync::tick);
		ServerPlayerEvents.JOIN.register(player -> LAST_SENT.remove(player.getUUID()));
		ServerPlayerEvents.LEAVE.register(player -> LAST_SENT.remove(player.getUUID()));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> LAST_SENT.clear());
	}

	private static void tick(MinecraftServer server) {
		if (server.getTickCount() % INTERVAL_TICKS != 0) {
			return;
		}
		// 플레이어마다 한 번만 만들고, 받는 사람의 아군(자기 자신 포함, 개인전은 자기 자신만) 것만 보낸다
		List<ServerPlayer> players = server.getPlayerList().getPlayers();
		Map<ServerPlayer, TeamEffectsPayload.Entry> entries = new HashMap<>();
		for (ServerPlayer player : players) {
			if (Relations.isPlaying(player)) {
				entries.put(player, entry(player));
			}
		}
		for (ServerPlayer player : players) {
			List<TeamEffectsPayload.Entry> allies = new ArrayList<>();
			for (ServerPlayer other : players) {
				TeamEffectsPayload.Entry e = entries.get(other);
				if (e != null && Relations.isAlly(player, other)) {
					allies.add(e);
				}
			}
			TeamEffectsPayload payload = new TeamEffectsPayload(List.copyOf(allies));
			if (payload.equals(LAST_SENT.get(player.getUUID()))) {
				continue;
			}
			LAST_SENT.put(player.getUUID(), payload);
			if (ServerPlayNetworking.canSend(player, TeamEffectsPayload.TYPE)) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}

	private static TeamEffectsPayload.Entry entry(ServerPlayer player) {
		List<Identifier> ids = new ArrayList<>();
		for (MobEffectInstance instance : StatusDisplay.visible(player)) {
			instance.getEffect().unwrapKey().ifPresent(key -> ids.add(key.identifier()));
		}
		return new TeamEffectsPayload.Entry(player.getUUID(), List.copyOf(ids));
	}
}

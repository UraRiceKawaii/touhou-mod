package com.touhoumod.effect;

import com.touhoumod.network.TeamEffectsPayload;
import com.touhoumod.team.Teams;
import com.touhoumod.team.ZoneTeam;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 탭 목록용: 같은 팀 플레이어가 받고 있는 효과를 {@link #INTERVAL_TICKS}마다 확인해, 바뀌었으면 그 팀 사람에게만 보낸다.
 * 상대 팀 효과는 보내지 않는다. 팀이 없으면 빈 목록. (내 버프창은 마크가 보내 주는 내 효과로 그린다.)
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
		// 팀마다 한 번만 만든다
		Map<ZoneTeam, List<TeamEffectsPayload.Entry>> byTeam = new EnumMap<>(ZoneTeam.class);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			ZoneTeam team = Teams.get(player);
			if (team != null) {
				byTeam.computeIfAbsent(team, t -> new ArrayList<>()).add(entry(player));
			}
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			ZoneTeam team = Teams.get(player);
			TeamEffectsPayload payload = new TeamEffectsPayload(
					team == null ? List.of() : List.copyOf(byTeam.getOrDefault(team, List.of())));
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

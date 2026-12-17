package com.touhoumod.level;

import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.PlayerCharacterData;
import com.touhoumod.contribution.Contributions;
import com.touhoumod.network.PlayerStatusPayload;
import com.touhoumod.ultimate.UltCharge;
import com.touhoumod.ultimate.UltimateGauge;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * 탭 플레이어 목록용: 모든 접속자의 레벨, 캐릭터, 궁극기 상태, 기여도를 {@link LevelConfig#STATUS_SYNC_INTERVAL_TICKS}마다
 * 확인해서, 지난번과 달라졌으면 모두에게 보낸다. 누가 접속하면 다음 확인 때 무조건 보낸다.
 */
final class PlayerStatusSync {
	private static PlayerStatusPayload lastSent;

	private PlayerStatusSync() {
	}

	static void register() {
		ServerTickEvents.END_SERVER_TICK.register(PlayerStatusSync::tick);
		ServerPlayerEvents.JOIN.register(player -> lastSent = null);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> lastSent = null);
	}

	private static void tick(MinecraftServer server) {
		if (server.getTickCount() % LevelConfig.STATUS_SYNC_INTERVAL_TICKS != 0) {
			return;
		}
		PlayerStatusPayload payload = snapshot(server);
		if (payload.equals(lastSent)) {
			return;
		}
		lastSent = payload;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (ServerPlayNetworking.canSend(player, PlayerStatusPayload.TYPE)) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}

	private static PlayerStatusPayload snapshot(MinecraftServer server) {
		List<PlayerStatusPayload.Entry> entries = new ArrayList<>();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			CharacterDefinition character = PlayerCharacterData.get(player);
			int percent = -1;
			boolean ready = false;
			if (character != null && character.hasUltimate()) {
				UltCharge charge = UltimateGauge.state(player, false);
				percent = (int) Math.floor(charge.fraction() * 100f);
				ready = charge.ready();
			}
			entries.add(new PlayerStatusPayload.Entry(player.getUUID(), PlayerLevels.level(player),
					character == null ? "" : character.id().toString(), percent, ready,
					Contributions.total(player.getUUID())));
		}
		return new PlayerStatusPayload(entries);
	}
}

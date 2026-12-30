package com.touhoumod.ffa;

import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.PlayerCharacterData;
import com.touhoumod.level.PlayerLevels;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.match.MatchModes;
import com.touhoumod.network.FfaResultPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * 개인전 결과 화면 정보를 보낸다: 게임이 끝나면 (강제로 멈춘 것 제외) 순위표를, 다음 게임이 시작되면 지우라고.
 * 화면은 클라이언트가 그린다 (1~3등 크게).
 */
public final class FfaResults {
	private static boolean shown;

	private FfaResults() {
	}

	public static void register() {
		MatchEvents.STARTED.register(server -> {
			if (shown) {
				shown = false;
				send(server, FfaResultPayload.CLEAR);
			}
		});
		MatchEvents.ENDED.register((server, winner, forced) -> {
			if (MatchModes.isFfa() && !forced) {
				shown = true;
				send(server, build(server));
			}
		});
	}

	private static FfaResultPayload build(MinecraftServer server) {
		List<FfaResultPayload.Row> rows = new ArrayList<>();
		for (FfaScores.Stats s : FfaScores.ranked()) {
			ServerPlayer online = server.getPlayerList().getPlayer(s.id());
			CharacterDefinition character = online == null ? null : PlayerCharacterData.get(online);
			rows.add(new FfaResultPayload.Row(s.id(), s.name(), FfaScores.rank(s.id()),
					character == null ? "" : character.id().toString(), online == null ? 1 : PlayerLevels.level(online),
					s.score(), s.kills(), s.deaths(), (int) Math.round(s.damage())));
		}
		return new FfaResultPayload(true, List.copyOf(rows));
	}

	private static void send(MinecraftServer server, FfaResultPayload payload) {
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (ServerPlayNetworking.canSend(p, FfaResultPayload.TYPE)) {
				ServerPlayNetworking.send(p, payload);
			}
		}
	}
}

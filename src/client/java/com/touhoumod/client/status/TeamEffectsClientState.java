package com.touhoumod.client.status;

import com.touhoumod.network.TeamEffectsPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 서버가 보낸 같은 팀 플레이어의 효과 (탭 목록 아이콘용, 렌더 스레드에서만 접근). 상대 팀 것은 오지 않는다. */
public final class TeamEffectsClientState {
	private static final Map<UUID, List<Identifier>> EFFECTS = new HashMap<>();

	private TeamEffectsClientState() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(TeamEffectsPayload.TYPE, (payload, context) -> {
			EFFECTS.clear();
			for (TeamEffectsPayload.Entry entry : payload.players()) {
				EFFECTS.put(entry.id(), entry.effects());
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(EFFECTS::clear));
	}

	/** 이 플레이어가 받고 있는 효과 id (같은 팀이 아니거나 없으면 빈 목록). */
	public static List<Identifier> effects(UUID id) {
		return EFFECTS.getOrDefault(id, List.of());
	}
}

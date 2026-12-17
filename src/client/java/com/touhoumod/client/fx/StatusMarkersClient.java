package com.touhoumod.client.fx;

import com.touhoumod.network.StatusMarkersPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 서버가 보낸 "몸 주변 표시가 있는 효과를 가진 엔티티" 목록 ({@code StatusMarkers}). 렌더 스레드에서만 접근한다.
 * 부활 보호 아이콘({@link ReviveGuardIcons}), 기절 별({@link DazedStars})이 쓴다.
 */
public final class StatusMarkersClient {
	private static Map<Identifier, List<Integer>> holders = Map.of();

	private StatusMarkersClient() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(StatusMarkersPayload.TYPE, (payload, context) -> {
			Map<Identifier, List<Integer>> map = new HashMap<>();
			for (StatusMarkersPayload.Entry entry : payload.markers()) {
				map.put(entry.effect(), entry.entityIds());
			}
			holders = map;
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> holders = Map.of()));
	}

	/** 이 효과를 가진 엔티티 id (없으면 빈 목록). */
	public static List<Integer> holders(Holder<MobEffect> effect) {
		return effect.unwrapKey().map(key -> holders.getOrDefault(key.identifier(), List.of())).orElse(List.of());
	}
}

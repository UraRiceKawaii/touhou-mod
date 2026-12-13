package com.touhoumod.client.zone;

import com.touhoumod.network.SpawnAreaSyncPayload;
import com.touhoumod.respawn.SpawnAreas;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import java.util.List;

/** 서버가 보낸 부활 지역 목록을 받아 클라이언트 쪽 보이지 않는 벽에 쓴다 ({@link SpawnAreas}). */
public final class SpawnAreaClientSync {
	private SpawnAreaClientSync() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(SpawnAreaSyncPayload.TYPE,
				(payload, context) -> SpawnAreas.setClient(payload.areas()));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> SpawnAreas.setClient(List.of()));
	}
}

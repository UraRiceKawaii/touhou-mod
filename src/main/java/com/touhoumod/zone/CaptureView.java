package com.touhoumod.zone;

import com.touhoumod.network.CaptureViewPayload;
import com.touhoumod.skill.fx.Cutscenes;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 점령 시점: 점령 시도 중인 플레이어 화면만 3인칭으로 바꾼다 (카메라는 클라이언트가 움직임).
 *
 * <p>매 틱 점령 시도 참여자 목록과 지난 틱에 시점을 보낸 목록을 비교해서, 새로 참여한 플레이어에게 시작,
 * 빠진 플레이어(성공, 취소, 사망, 게임 종료 등 이유와 관계없이)에게 끝 패킷을 보낸다.
 * 카메라 연출을 끈 플레이어(/touhou settings cutscene off)는 시점이 바뀌지 않는다. 점령 중에 끄면 바로 끝난다.
 */
public final class CaptureView {
	/** 점령 시점을 보고 있는 플레이어 → 점령지 번호. */
	private static final Map<UUID, Integer> VIEWING = new HashMap<>();

	private CaptureView() {
	}

	/** {@link ZoneCapture#register()} 뒤에 부를 것 (같은 틱의 점령 판정 결과를 바로 반영한다). */
	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(CaptureView::tick);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> VIEWING.remove(handler.player.getUUID()));
	}

	/** 이 플레이어의 시점을 보낸 적이 없는 것으로 한다: 점령 중이면 다음 틱에 다시 보낸다 (화면 복구). */
	public static void resend(ServerPlayer player) {
		VIEWING.remove(player.getUUID());
	}

	private static void tick(MinecraftServer server) {
		Map<UUID, CaptureZone> attempting = new HashMap<>();
		for (CaptureZone zone : Zones.data(server).zones) {
			for (UUID uuid : zone.attempters) {
				attempting.put(uuid, zone);
			}
		}
		for (ServerLevel level : server.getAllLevels()) {
			for (ServerPlayer player : level.players()) {
				UUID uuid = player.getUUID();
				CaptureZone zone = attempting.get(uuid);
				if (zone != null && (zone.dimension() != level.dimension() || !Cutscenes.enabled(player))) {
					zone = null;
				}
				Integer previous = VIEWING.get(uuid);
				Integer current = zone == null ? null : zone.id();
				if (Objects.equals(previous, current)) {
					continue;
				}
				if (current == null) {
					VIEWING.remove(uuid);
					send(player, CaptureViewPayload.stop());
				} else {
					VIEWING.put(uuid, current);
					send(player, new CaptureViewPayload(current, zone.pillarBase()));
				}
			}
		}
	}

	private static void send(ServerPlayer player, CaptureViewPayload payload) {
		if (ServerPlayNetworking.canSend(player, CaptureViewPayload.TYPE)) {
			ServerPlayNetworking.send(player, payload);
		}
	}
}

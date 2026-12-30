package com.touhoumod.client.ffa;

import com.touhoumod.client.zone.ZoneWaypointHud;
import com.touhoumod.match.ModeState;
import com.touhoumod.network.FfaStatePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 서버가 보낸 개인전 게임 상황 ({@link FfaStatePayload}): 거점 상태, 순위. 개인전 게임 중에만 값이 있다.
 * 거점 색: 빈 곳 회색, 혼자 노랑, 여럿 빨강.
 */
public final class FfaZoneClient {
	public static final int EMPTY_RGB = 0x9A9A9A;
	public static final int ALONE_RGB = 0xFFD84A;
	public static final int CONTESTED_RGB = 0xFF4444;

	private static FfaStatePayload state = FfaStatePayload.INACTIVE;

	private FfaZoneClient() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(FfaStatePayload.TYPE, (payload, context) -> state = payload);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() ->
				state = FfaStatePayload.INACTIVE));
	}

	/** 개인전 게임 중인지 (이 클라이언트가 아는 한). */
	public static boolean active() {
		return state.active() && ModeState.of(true).isFfa();
	}

	public static List<FfaStatePayload.Zone> zones() {
		return active() ? state.zones() : List.of();
	}

	/** 참가자 (순위 순서). */
	public static List<FfaStatePayload.Player> players() {
		return active() ? state.players() : List.of();
	}

	/** 이 사람 (없으면 null). */
	public static FfaStatePayload.Player player(UUID id) {
		for (FfaStatePayload.Player p : players()) {
			if (p.id().equals(id)) {
				return p;
			}
		}
		return null;
	}

	/** 나 (참가자가 아니면 null). */
	public static FfaStatePayload.Player me() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player == null ? null : player(mc.player.getUUID());
	}

	/** 1위인지 (왕관). */
	public static boolean isLeader(UUID id) {
		FfaStatePayload.Player p = player(id);
		return p != null && p.leader();
	}

	public static int rgb(int zoneState) {
		return switch (zoneState) {
			case FfaStatePayload.ALONE -> ALONE_RGB;
			case FfaStatePayload.CONTESTED -> CONTESTED_RGB;
			default -> EMPTY_RGB;
		};
	}

	/** 화면 거점 아이콘 ({@link ZoneWaypointHud}): 개인전 게임 중이 아니면 빈 목록. */
	public static List<ZoneWaypointHud.Marker> markers() {
		List<ZoneWaypointHud.Marker> list = new ArrayList<>();
		for (FfaStatePayload.Zone z : zones()) {
			list.add(new ZoneWaypointHud.Marker(z.label(), z.pos().below(), rgb(z.state())));
		}
		return list;
	}
}

package com.touhoumod.client.zone;

import com.touhoumod.match.ModeState;
import com.touhoumod.network.ZoneSyncPayload;
import com.touhoumod.team.ZoneTeam;
import com.touhoumod.zone.ZoneConfig;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

import java.util.List;

/**
 * 서버가 보낸 이 차원의 점령지 상태 (클라이언트). 월드 표시({@link ZoneWorldMarkers})와
 * 화면 현황({@link com.touhoumod.client.hud.MatchHud})이 같이 읽는다. 렌더 스레드에서만 접근.
 */
public final class ZoneClientState {
	private static List<ZoneSyncPayload.Entry> zones = List.of();
	private static long receivedTime;
	private static ClientLevel receivedLevel;

	private ZoneClientState() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(ZoneSyncPayload.TYPE, (payload, context) -> {
			ClientLevel level = context.client().level;
			zones = payload.zones();
			receivedLevel = level;
			receivedTime = level == null ? 0L : level.getGameTime();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			zones = List.of();
			receivedLevel = null;
		}));
	}

	/** 지금 월드의 점령지 목록. 다른 월드의 상태이거나 아직 못 받았으면 빈 목록. */
	public static List<ZoneSyncPayload.Entry> zones() {
		ClientLevel level = Minecraft.getInstance().level;
		if (ModeState.of(true).isFfa()) {
			return List.of(); // 개인전에서는 팀전 점령지를 쓰지 않는다 (보이지도 않음)
		}
		return level != null && level == receivedLevel ? zones : List.of();
	}

	/** 지금 게임 시간 (틱, 프레임 보간 포함). */
	public static double gameTime(float partialTick) {
		ClientLevel level = Minecraft.getInstance().level;
		return level == null ? 0.0 : level.getGameTime() + partialTick;
	}

	/** 점령 진행률 (0~1): 받은 값 + 속도 x 받은 뒤 지난 시간. */
	public static double progress(ZoneSyncPayload.Entry zone, float partialTick) {
		double age = gameTime(partialTick) - receivedTime;
		return Math.max(0.0, Math.min(1.0, zone.progress() + zone.rate() * age));
	}

	/** 소유 팀 색 (중립이면 회색). */
	public static int ownerRgb(ZoneSyncPayload.Entry zone) {
		ZoneTeam owner = ZoneTeam.fromByte(zone.owner());
		return owner == null ? ZoneConfig.NEUTRAL_RGB : owner.rgb();
	}

	/**
	 * 표시 색: 소유 팀 색. 점령 시도 중이면 소유 색과 시도 팀 색 사이를 오가며 깜빡인다.
	 */
	public static int displayRgb(ZoneSyncPayload.Entry zone, float partialTick) {
		int base = ownerRgb(zone);
		ZoneTeam capturing = ZoneTeam.fromByte(zone.capturing());
		if (capturing == null) {
			return base;
		}
		return lerp(base, capturing.rgb(), ZoneConfig.blink(gameTime(partialTick)));
	}

	static int lerp(int a, int b, double t) {
		int r = (int) Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
		int g = (int) Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
		int bl = (int) Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
		return (r << 16) | (g << 8) | bl;
	}
}

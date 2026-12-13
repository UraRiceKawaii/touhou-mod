package com.touhoumod.client.hud;

import com.touhoumod.network.MatchSyncPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/** 서버가 보낸 게임 진행 상태 (클라이언트). 받은 뒤에는 게임 시간으로 이어서 센다. 렌더 스레드에서만 접근. */
public final class MatchClientState {
	private static boolean running;
	private static int remainingTicks;
	private static long receivedTime;

	private MatchClientState() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(MatchSyncPayload.TYPE, (payload, context) -> {
			running = payload.running();
			remainingTicks = payload.remainingTicks();
			ClientLevel level = context.client().level;
			receivedTime = level == null ? 0L : level.getGameTime();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> running = false));
	}

	public static boolean running() {
		return running;
	}

	/** 남은 시간 (틱, 0 이상). */
	public static int remainingTicks() {
		ClientLevel level = Minecraft.getInstance().level;
		if (!running || level == null) {
			return 0;
		}
		long elapsed = Math.max(0L, level.getGameTime() - receivedTime);
		return (int) Math.max(0L, remainingTicks - elapsed);
	}
}

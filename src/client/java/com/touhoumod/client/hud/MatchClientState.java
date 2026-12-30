package com.touhoumod.client.hud;

import com.touhoumod.match.ModeState;
import com.touhoumod.network.MatchModePayload;
import com.touhoumod.network.MatchSyncPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

import java.util.Set;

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
		// 게임 방식과 개인전 참가자: 클라이언트의 적, 아군 판정(team.Relations)이 쓴다
		ClientPlayNetworking.registerGlobalReceiver(MatchModePayload.TYPE, (payload, context) ->
				ModeState.setClient(new ModeState(payload.mode(), Set.copyOf(payload.participants()))));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			running = false;
			ModeState.setClient(ModeState.DEFAULT);
		}));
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

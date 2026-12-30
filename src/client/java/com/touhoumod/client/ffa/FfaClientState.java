package com.touhoumod.client.ffa;

import com.touhoumod.ffa.FfaArenas;
import com.touhoumod.ffa.FfaWalls;
import com.touhoumod.network.FfaArenaPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/**
 * 서버가 보낸 개인전 범위, 거점, 부활 지점 ({@link FfaArenaPayload}). 경계벽 충돌({@link FfaWalls})도 여기서 맞춘다.
 */
public final class FfaClientState {
	private static FfaArenaPayload state;

	private FfaClientState() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(FfaArenaPayload.TYPE, (payload, context) -> {
			state = payload;
			FfaWalls.setClient(payload.hasArena() && payload.walls()
					? FfaWalls.Bounds.of(payload.dimension(), payload.minX(), payload.maxX(), payload.minZ(),
							payload.maxZ(), payload.floorY())
					: null);
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			state = null;
			FfaWalls.setClient(null);
		}));
	}

	/** 받은 상태 (아직 없으면 null). */
	public static FfaArenaPayload state() {
		return state;
	}

	/** 지금 단계. */
	public static FfaArenas.Stage stage() {
		FfaArenaPayload s = state;
		return s == null ? FfaArenas.Stage.SETUP : FfaArenas.Stage.values()[s.stage()];
	}

	/** 범위가 있고 내가 그 차원에 있는지. */
	public static boolean arenaHere() {
		FfaArenaPayload s = state;
		Minecraft mc = Minecraft.getInstance();
		return s != null && s.hasArena() && mc.level != null
				&& mc.level.dimension().identifier().toString().equals(s.dimension());
	}
}

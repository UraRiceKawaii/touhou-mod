package com.touhoumod.client.ffa;

import com.touhoumod.client.hud.MatchClientState;
import com.touhoumod.client.render.CanvasScreen;
import com.touhoumod.ffa.FfaConfig;
import com.touhoumod.network.FfaResultPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.chat.Component;

/**
 * 개인전 결과 ({@link FfaResultPayload})와 결과 화면을 여는 때 (팀전 결과 화면과 같은 규칙).
 * <ul>
 *   <li>게임이 끝나면 {@link FfaConfig#RESULT_SCREEN_SECONDS}초 동안 자동으로 뜬다.</li>
 *   <li>그 뒤 다음 게임 전까지는 탭을 누르고 있는 동안 보인다.</li>
 * </ul>
 */
public final class FfaResultClientState {
	private static FfaResultPayload result;
	private static int autoPendingTicks;
	private static boolean waitRelease;
	private static FfaResultScreen screen;

	private FfaResultClientState() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(FfaResultPayload.TYPE, (payload, context) -> {
			if (!payload.active()) {
				clear();
				return;
			}
			result = payload;
			autoPendingTicks = FfaConfig.RESULT_SCREEN_SECONDS * 20;
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(FfaResultClientState::clear));
	}

	public static boolean available() {
		return result != null && !MatchClientState.running();
	}

	public static FfaResultPayload result() {
		return available() ? result : null;
	}

	public static boolean showing() {
		return screen != null && CanvasScreen.isShowing(screen);
	}

	private static void tick() {
		if (!available()) {
			autoPendingTicks = 0;
			return;
		}
		if (autoPendingTicks > 0) {
			autoPendingTicks--;
		}
		if (showing()) {
			return;
		}
		if (waitRelease) {
			if (CanvasScreen.playerListKeyDown()) {
				return;
			}
			waitRelease = false;
		}
		if (!CanvasScreen.noScreenOpen()) {
			return;
		}
		if (autoPendingTicks > 0) {
			open(false, autoPendingTicks);
			autoPendingTicks = 0;
		} else if (CanvasScreen.playerListKeyDown()) {
			open(true, 0);
		}
	}

	private static void open(boolean held, int ticks) {
		screen = new FfaResultScreen(held, ticks);
		CanvasScreen.open(Component.translatable("result.touhoumod.ffa.title"), screen);
	}

	static void onClosed(FfaResultScreen closed) {
		if (screen == closed) {
			screen = null;
			waitRelease = true;
		}
	}

	private static void clear() {
		result = null;
		autoPendingTicks = 0;
		if (screen != null) {
			CanvasScreen.close(screen);
			screen = null;
		}
	}
}

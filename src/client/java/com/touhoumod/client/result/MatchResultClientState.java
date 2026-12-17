package com.touhoumod.client.result;

import com.touhoumod.client.hud.MatchClientState;
import com.touhoumod.client.render.CanvasScreen;
import com.touhoumod.contribution.ContributionConfig;
import com.touhoumod.network.MatchResultPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.chat.Component;

import java.util.UUID;

/**
 * 서버가 보낸 마지막 게임 결과 (클라이언트, 렌더 스레드에서만 접근)와 결과 화면을 여는 때.
 *
 * <ul>
 *   <li>게임이 끝나면 결과 화면이 {@link ContributionConfig#RESULT_SCREEN_SECONDS}초 동안 자동으로 뜬다
 *       (채팅 등 다른 화면이 열려 있으면 그 시간 안에 닫히는 대로).</li>
 *   <li>그 뒤 다음 게임이 시작되기 전까지는 탭을 누르고 있는 동안 결과 화면이 보인다 (마우스를 쓸 수 있다).</li>
 *   <li>다음 게임이 시작되면 서버가 결과를 지운다.</li>
 * </ul>
 */
public final class MatchResultClientState {
	private static MatchResultPayload result;
	/** 자동으로 띄울 결과 화면이 남은 틱 (다른 화면이 열려 있어 기다리는 중). 0이면 없음. */
	private static int autoPendingTicks;
	/** 결과 화면이 닫힌 뒤 탭을 아직 떼지 않았으면 다시 열지 않는다. */
	private static boolean waitRelease;
	private static MatchResultScreen screen;

	private MatchResultClientState() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(MatchResultPayload.TYPE, (payload, context) -> {
			if (!payload.active()) {
				clear();
				return;
			}
			result = payload;
			autoPendingTicks = payload.fresh() ? ContributionConfig.RESULT_SCREEN_SECONDS * 20 : 0;
			if (screen != null) {
				screen.setResult(payload);
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(MatchResultClientState::clear));
	}

	/** 지금 보여 줄 결과가 있는지 (결과가 있고 게임 중이 아님). */
	public static boolean available() {
		return result != null && !MatchClientState.running();
	}

	/** 보여 줄 결과 (없으면 null). */
	public static MatchResultPayload result() {
		return available() ? result : null;
	}

	/** 결과에서 이 플레이어 줄 (없으면 null). */
	public static MatchResultPayload.Row row(UUID id) {
		MatchResultPayload current = result();
		if (current == null) {
			return null;
		}
		for (MatchResultPayload.Row row : current.rows()) {
			if (row.id().equals(id)) {
				return row;
			}
		}
		return null;
	}

	/** 결과 화면이 열려 있는지. */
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
		screen = new MatchResultScreen(result, held, ticks);
		CanvasScreen.open(Component.translatable("result.touhoumod.title"), screen);
	}

	/** 결과 화면이 닫혔다 (MatchResultScreen이 부른다). */
	static void onClosed(MatchResultScreen closed) {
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

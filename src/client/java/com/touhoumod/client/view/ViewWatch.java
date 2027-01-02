package com.touhoumod.client.view;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.cutscene.BreakthroughCamera;
import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.cutscene.CutsceneDirector;
import com.touhoumod.client.drive.DriveClient;
import com.touhoumod.client.scope.ScopeClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import org.lwjgl.sdl.SDLMouse;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 화면이 저절로 계속 돌아가는 것을 감지해, 그때 켜져 있던 상태와 회전을 바꾼 코드를 클라이언트 로그에 남긴다.
 * 한 번 돌아가기 시작하면 멈출 때까지 한 번만 남긴다. 화면은 바꾸지 않는다 (되돌리는 것은 {@link ViewReset}).
 *
 * <ul>
 *   <li><b>입력 없음</b>: 마우스 이동 신호가 없는데 {@link #SILENT_TICKS}틱 동안 계속 돌았다. 코드가 돌리고 있는 것.</li>
 *   <li><b>마우스 신호</b>: 마우스 이동 신호가 {@link #STEADY_TICKS}틱 동안 쉬지 않고 한쪽으로 들어왔다. 마우스를 멈췄는데도
 *       이 기록이 남으면 원인은 모드의 회전 코드가 아니라 입력 쪽이다 (정말로 직접 계속 돌린 것일 수도 있다).</li>
 * </ul>
 * 평소에는 숫자만 비교하고, 의심스러울 때만 회전을 바꾼 코드를 찾는다.
 */
public final class ViewWatch {
	private static final int SILENT_TICKS = 20;
	private static final int STEADY_TICKS = 100;
	/** 이만큼 이어지면 회전을 바꾼 코드를 모으기 시작한다 (틱). */
	private static final int SILENT_SUSPECT = 6;
	private static final int STEADY_SUSPECT = 80;
	/** 이만큼 멈춰 있으면 끝난 것으로 본다. 다음에 또 돌면 새로 기록한다 (틱). */
	private static final int CALM_TICKS = 20;
	/** 한 틱에 이보다 적게 돌면 멈춘 것 (도). */
	private static final float MIN_TURN = 0.01f;
	/** 마우스 신호가 화면에 나타나기까지 봐주는 시간 (틱). */
	private static final int INPUT_GRACE = 2;
	private static final int STACK_DEPTH = 8;

	private static LocalPlayer watched;
	private static float playerYaw;
	private static float playerPitch;
	private static float cameraYaw;
	private static float cameraPitch;

	private static int silent;
	private static int steady;
	private static int steadySign;
	private static int calm;
	private static boolean logged;
	/** 이번에 돌기 시작한 뒤 돈 각도 (도). */
	private static double turned;

	private static int ticks;
	private static int lastMouseTick = -1000;
	private static int mouseSignals;
	private static double mouseX;
	private static double mouseY;

	private static boolean tracing;
	private static final Map<String, Integer> CALLERS = new LinkedHashMap<>();

	private static String lastScreen = "-";
	private static String currentScreen = "-";
	private static int screenTick;

	private ViewWatch() {
	}

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(ViewWatch::tick);
	}

	/** 매 프레임: 이번에 쌓인 마우스 이동량 (믹스인이 부른다). */
	public static void mouseMoved(double dx, double dy) {
		if (dx != 0.0 || dy != 0.0) {
			lastMouseTick = ticks;
			mouseSignals++;
			mouseX += dx;
			mouseY += dy;
		}
	}

	/** 내 플레이어나 카메라의 방향이 바뀌었다 (믹스인이 부른다). 의심스러울 때만 부른 코드를 적어 둔다. */
	public static void rotated() {
		if (tracing) {
			CALLERS.merge(caller(), 1, Integer::sum);
		}
	}

	private static String caller() {
		return StackWalker.getInstance().walk(frames -> frames
				.filter(f -> !f.getClassName().equals(ViewWatch.class.getName()) && !f.getMethodName().startsWith("handler$"))
				.limit(STACK_DEPTH)
				.map(f -> f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1) + "." + f.getMethodName())
				.collect(Collectors.joining(" < ")));
	}

	private static void tick(Minecraft mc) {
		ticks++;
		trackScreen(mc.gui.screen());
		LocalPlayer player = mc.player;
		if (player == null || player != watched || mc.getCameraEntity() != player || player.isPassenger()
				|| player.isSleeping() || !player.isAlive()) {
			watched = player;
			remember(mc, player);
			silent = steady = calm = 0;
			logged = false;
			endTrace();
			return;
		}
		Camera camera = mc.gameRenderer.mainCamera();
		float yawTurn = Mth.wrapDegrees(player.getYRot() - playerYaw);
		double playerTurn = Math.max(Math.abs(yawTurn), Math.abs(player.getXRot() - playerPitch));
		double cameraTurn = CutsceneDirector.isRunning() || BreakthroughCamera.isActive() ? 0.0 // 궁극기 연출은 카메라를 일부러 돌린다
				: Math.max(Math.abs(Mth.wrapDegrees(camera.yRot() - cameraYaw)), Math.abs(camera.xRot() - cameraPitch));
		remember(mc, player);
		double turn = Math.max(playerTurn, cameraTurn);
		if (turn < MIN_TURN) {
			silent = steady = 0;
			if (++calm >= CALM_TICKS) {
				logged = false;
			}
			endTrace();
			return;
		}
		calm = 0;
		turned += turn;
		boolean input = ticks - lastMouseTick <= INPUT_GRACE;
		silent = input ? 0 : silent + 1;
		int sign = Math.abs(yawTurn) < MIN_TURN ? 0 : yawTurn > 0 ? 1 : -1;
		steady = input && sign != 0 && sign == steadySign ? steady + 1 : 0;
		steadySign = sign;
		boolean suspect = !logged && (silent >= SILENT_SUSPECT || steady >= STEADY_SUSPECT);
		if (!suspect) {
			endTrace();
			return;
		}
		tracing = true;
		if (silent >= SILENT_TICKS || steady >= STEADY_TICKS) {
			logged = true;
			TouhouMod.LOGGER.warn("[화면 회전 감지] {} | 회전 {}도, 이번 틱 플레이어 {}도, 카메라 {}도 | {} | 회전을 바꾼 코드: {}",
					silent >= SILENT_TICKS ? "입력 없음: 마우스 신호 없이 계속 돌아감"
							: "마우스 신호: 마우스 이동 신호가 한쪽으로 계속 들어옴 (직접 돌린 것일 수도 있음)",
					format(turned), format(playerTurn), format(cameraTurn), describe(mc), CALLERS);
			endTrace();
		}
	}

	private static void endTrace() {
		tracing = false;
		CALLERS.clear();
		if (silent == 0 && steady == 0) {
			turned = 0.0;
			mouseSignals = 0;
			mouseX = mouseY = 0.0;
		}
	}

	private static void remember(Minecraft mc, LocalPlayer player) {
		if (player != null) {
			playerYaw = player.getYRot();
			playerPitch = player.getXRot();
			cameraYaw = mc.gameRenderer.mainCamera().yRot();
			cameraPitch = mc.gameRenderer.mainCamera().xRot();
		}
	}

	private static void trackScreen(Screen screen) {
		String name = screen == null ? "-" : screen.getClass().getSimpleName();
		if (!name.equals(currentScreen)) {
			lastScreen = currentScreen;
			currentScreen = name;
			screenTick = ticks;
		}
	}

	private static String format(double value) {
		return String.format(Locale.ROOT, "%.2f", value);
	}

	/** 화면에 영향을 주는 지금 상태를 한 줄로 (로그용). */
	static String describe(Minecraft mc) {
		LocalPlayer player = mc.player;
		List<String> parts = new ArrayList<>();
		if (player != null) {
			parts.add("효과=" + player.getActiveEffectsMap().keySet().stream().map(e -> e.getRegisteredName()).sorted().toList());
			parts.add("손=" + player.getMainHandItem().getItem());
			parts.add("사용 중=" + player.isUsingItem());
		}
		parts.add("시점=" + mc.options.getCameraType());
		parts.add("카메라 덮어쓰기=" + CameraControl.source());
		parts.add("조준경=" + ScopeClient.aiming() + "(감도 x" + ScopeClient.sensitivity() + ")");
		parts.add("주행=" + DriveClient.driving());
		parts.add("카메라 주인=" + (mc.getCameraEntity() == player ? "나" : String.valueOf(mc.getCameraEntity())));
		parts.add("화면=" + currentScreen + "(" + (ticks - screenTick) + "틱 전부터, 그 전 " + lastScreen + ")");
		parts.add("창 활성=" + mc.isWindowActive());
		parts.add("마우스 잡음=" + mc.mouseHandler.isMouseGrabbed() + "/상대 모드="
				+ SDLMouse.SDL_GetWindowRelativeMouseMode(mc.getWindow().handle()));
		parts.add("마우스 신호=" + mouseSignals + "번 (" + format(mouseX) + ", " + format(mouseY) + ")");
		parts.add("시네마틱 카메라=" + mc.options.smoothCamera);
		List<String> keys = new ArrayList<>();
		for (KeyMapping key : mc.options.keyMappings) {
			if (key.isDown()) {
				keys.add(key.getName());
			}
		}
		parts.add("눌린 키=" + keys);
		return String.join(", ", parts);
	}
}

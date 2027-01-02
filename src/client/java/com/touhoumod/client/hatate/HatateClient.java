package com.touhoumod.client.hatate;

import com.touhoumod.effect.HiddenBodies;
import com.touhoumod.team.Relations;
import com.touhoumod.TouhouMod;
import com.touhoumod.character.roster.Hatate;
import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.fx.ClientFx;
import com.touhoumod.client.fx.EntityFlashEffect;
import com.touhoumod.client.level.LevelClientState;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import com.touhoumod.client.render.ScreenProjection;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.network.CameraModePayload;
import com.touhoumod.network.PhotoFlashPayload;
import com.touhoumod.network.PlayerStatusPayload;
import com.touhoumod.network.ViewfinderFitPayload;
import com.touhoumod.skill.Viewfinder;
import com.touhoumod.team.Teams;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/**
 * 하타테 화면 전용 표시.
 *
 * <ul>
 *   <li>패시브: 하타테를 고른 플레이어의 조준선을 카메라 초점 모양으로 바꾼다
 *       (그림: {@code textures/gui/sprites/hud/hatate_crosshair.png}).</li>
 *   <li>카메라 모드(풀 파노라마 샷): 화면 가운데 뷰파인더 사각형 테두리, 바깥은 어둡게, 남은 시간.
 *       뷰파인더 안에 보이고 사거리 안이며 가려지지 않은 상대 팀 플레이어에게 발광 테두리 (내 화면에서만).
 *       뷰파인더가 화면보다 크면 화면에 맞게 최대한 크게 줄이고, 줄인 크기를 서버에 알려 판정도 맞춘다.
 *       판정은 서버와 같은 {@link Viewfinder}.</li>
 *   <li>촬영 순간: 화면 전체가 하얗게 번쩍이고, 찍힌 상대 몸이 짧게 번쩍인다 (몸 번쩍임은 모두에게).</li>
 * </ul>
 */
public final class HatateClient {
	// ===================== 모습 (여기서 바꾼다) =====================

	private static final Identifier CROSSHAIR = TouhouMod.id("hud/hatate_crosshair");
	/** 조준선 그림 크기 (GUI 픽셀, 바닐라 조준선 15). */
	private static final int CROSSHAIR_SIZE = 15;
	/** 뷰파인더 바깥 어둡게 (0xAARRGGBB), 테두리 색, 모서리 꺾쇠 길이와 굵기 (GUI 픽셀). */
	private static final int OUTSIDE_SHADE = 0x66000000;
	private static final int FRAME_COLOR = 0xC0FFFFFF;
	private static final int CORNER_COLOR = 0xFFFFFFFF;
	private static final int CORNER_LENGTH = 14;
	private static final int CORNER_THICKNESS = 2;
	/** 뷰파인더가 화면보다 클 때 화면 가장자리에 남기는 여백 (GUI 픽셀). */
	private static final int SCREEN_MARGIN = 3;
	/** 촬영 플래시 시간 (틱). */
	private static final int FLASH_TICKS = 12;
	/** 찍힌 상대 몸 번쩍임 시간 (틱), 색. */
	private static final int BODY_FLASH_TICKS = 8;
	private static final int BODY_FLASH_CORE = 0xFFFFFF;
	private static final int BODY_FLASH_GLOW = 0xE0EEFF;

	// ===================== 상태 =====================

	/** 지금 카메라 모드의 뷰파인더 (서버가 보낸 값). 카메라 모드가 아니면 null. */
	private static Viewfinder viewfinder;
	/** 화면에 맞게 줄인 뷰파인더 (화면보다 작으면 viewfinder 그대로). 표시, 발광 테두리, 서버 판정 모두 이것. */
	private static Viewfinder fitted;
	/** 마지막으로 서버에 알린 크기 (바뀌었을 때만 다시 보낸다). */
	private static float sentWidth = -1f;
	private static float sentHeight = -1f;
	/** 지금 뷰파인더에 찍히는 상대 팀 플레이어 (발광 테두리). */
	private static final Set<Integer> HIGHLIGHTED = new HashSet<>();
	/** 촬영 플래시를 시작한 게임 시간 (없으면 -1). */
	private static long flashStart = -1;

	private HatateClient() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(CameraModePayload.TYPE, (payload, context) -> {
			viewfinder = new Viewfinder(payload.halfWidthDeg(), payload.halfHeightDeg(), payload.range());
			fitted = viewfinder;
			sentWidth = -1f;
			sentHeight = -1f;
		});
		ClientPlayNetworking.registerGlobalReceiver(PhotoFlashPayload.TYPE, (payload, context) -> {
			Minecraft mc = context.client();
			if (mc.player != null && mc.player.getId() == payload.casterId() && mc.level != null) {
				flashStart = mc.level.getGameTime();
			}
			for (int id : payload.targetIds()) {
				ClientFx.add(new EntityFlashEffect(-1, id, BODY_FLASH_TICKS, BODY_FLASH_CORE, BODY_FLASH_GLOW,
						mc.player != null && mc.player.getId() == id));
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			viewfinder = null;
			fitted = null;
			HIGHLIGHTED.clear();
			flashStart = -1;
		}));
		ClientTickEvents.END_CLIENT_TICK.register(client -> updateTargets());
		HudRender.replaceCrosshairWhen(HatateClient::customCrosshair, HatateClient::drawCrosshair);
		HudRender.register(TouhouMod.id("hatate_camera"), HatateClient::drawCamera);
	}

	/** 발광 테두리를 그릴 엔티티인지 (내 화면, 카메라 모드 중 찍히는 상대 팀 플레이어). */
	public static boolean isHighlighted(Entity entity) {
		return !HIGHLIGHTED.isEmpty() && HIGHLIGHTED.contains(entity.getId());
	}

	private static boolean inCameraMode(LocalPlayer player) {
		return player != null && viewfinder != null && player.hasEffect(ModEffects.CAMERA_MODE);
	}

	/** 카메라 모드 중 매 틱: 뷰파인더에 찍히는 상대 팀 플레이어를 다시 고른다. */
	private static void updateTargets() {
		HIGHLIGHTED.clear();
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (mc.level == null || !inCameraMode(player)) {
			if (player == null || !player.hasEffect(ModEffects.CAMERA_MODE)) {
				viewfinder = null;
				fitted = null;
			}
			return;
		}
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getViewVector(1.0f);
		fitted = fitToScreen(mc, look);
		if (Math.abs(fitted.halfWidthDeg() - sentWidth) > 0.05 || Math.abs(fitted.halfHeightDeg() - sentHeight) > 0.05) {
			sentWidth = (float) fitted.halfWidthDeg();
			sentHeight = (float) fitted.halfHeightDeg();
			ClientPlayNetworking.send(new ViewfinderFitPayload(sentWidth, sentHeight));
		}
		for (Player other : mc.level.players()) {
			if (other != player && !other.isSpectator() && other.isAlive() && !Relations.isAlly(player, other)
					&& !HiddenBodies.untargetable(other)
					&& fitted.captures(mc.level, player, eye, look, other)) {
				HIGHLIGHTED.add(other.getId());
			}
		}
	}

	// ===================== 조준선 =====================

	private static boolean customCrosshair() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || CameraControl.isDetached()) {
			return false;
		}
		if (inCameraMode(player)) {
			return true; // 카메라 모드에서는 뷰파인더가 조준선을 대신한다 (아무것도 그리지 않음)
		}
		PlayerStatusPayload.Entry status = LevelClientState.status(player.getUUID());
		return status != null && TouhouMod.id(Hatate.ID).toString().equals(status.character()); // 상태의 캐릭터는 "touhoumod:hatate"
	}

	private static void drawCrosshair(HudCanvas canvas) {
		if (inCameraMode(Minecraft.getInstance().player) || !Minecraft.getInstance().options.getCameraType()
				.isFirstPerson()) {
			return;
		}
		int x = (canvas.width() - CROSSHAIR_SIZE) / 2;
		int y = (canvas.height() - CROSSHAIR_SIZE) / 2;
		canvas.sprite(CROSSHAIR, x, y, CROSSHAIR_SIZE, CROSSHAIR_SIZE);
	}

	// ===================== 카메라 화면 =====================

	private static void drawCamera(HudCanvas canvas) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player != null && inCameraMode(player) && !CameraControl.isDetached()) {
			drawViewfinder(canvas, player);
		}
		drawFlash(canvas);
	}

	private static void drawViewfinder(HudCanvas canvas, LocalPlayer player) {
		int[] rect = viewfinderRect(canvas, player);
		int w = canvas.width();
		int h = canvas.height();
		int x0 = rect[0];
		int y0 = rect[1];
		int x1 = rect[2];
		int y1 = rect[3];
		// 바깥 어둡게
		canvas.fill(0, 0, w, y0, OUTSIDE_SHADE);
		canvas.fill(0, y1, w, h, OUTSIDE_SHADE);
		canvas.fill(0, y0, x0, y1, OUTSIDE_SHADE);
		canvas.fill(x1, y0, w, y1, OUTSIDE_SHADE);
		// 테두리와 모서리 꺾쇠
		canvas.outline(x0, y0, x1, y1, FRAME_COLOR);
		int l = CORNER_LENGTH;
		int t = CORNER_THICKNESS;
		canvas.fill(x0, y0, x0 + l, y0 + t, CORNER_COLOR);
		canvas.fill(x0, y0, x0 + t, y0 + l, CORNER_COLOR);
		canvas.fill(x1 - l, y0, x1, y0 + t, CORNER_COLOR);
		canvas.fill(x1 - t, y0, x1, y0 + l, CORNER_COLOR);
		canvas.fill(x0, y1 - t, x0 + l, y1, CORNER_COLOR);
		canvas.fill(x0, y1 - l, x0 + t, y1, CORNER_COLOR);
		canvas.fill(x1 - l, y1 - t, x1, y1, CORNER_COLOR);
		canvas.fill(x1 - t, y1 - l, x1, y1, CORNER_COLOR);
		// 가운데 초점 십자
		int cx = (x0 + x1) / 2;
		int cy = (y0 + y1) / 2;
		canvas.fill(cx - 5, cy, cx + 6, cy + 1, FRAME_COLOR);
		canvas.fill(cx, cy - 5, cx + 1, cy + 6, FRAME_COLOR);
		// 남은 시간, 찍히는 수
		MobEffectInstance mode = player.getEffect(ModEffects.CAMERA_MODE);
		if (mode != null) {
			String left = String.format("● %.1f", mode.getDuration() / 20.0);
			canvas.text(left, x0 + 4, y0 + 5, 0xFFFF5555);
		}
		String count = "[" + HIGHLIGHTED.size() + "]";
		canvas.text(count, x1 - 4 - canvas.textWidth(count), y0 + 5, 0xFFFFFFFF);
	}

	/**
	 * 뷰파인더가 화면보다 크면 화면에 맞게 (가장자리 {@link #SCREEN_MARGIN}픽셀 남기고) 최대한 크게 줄인 크기.
	 * 화면 위치는 보는 방향에서의 각도의 tan에 비례하므로, 넘친 비율만큼 tan을 줄인다. 아직 월드를 그리지 않았으면 그대로.
	 */
	private static Viewfinder fitToScreen(Minecraft mc, Vec3 look) {
		Vec3 camera = ScreenProjection.camera();
		if (camera == null) {
			return viewfinder;
		}
		Vec3 f = look.normalize();
		Vec3[] basis = Viewfinder.basis(f);
		double tx = Math.tan(Math.toRadians(viewfinder.halfWidthDeg()));
		double ty = Math.tan(Math.toRadians(viewfinder.halfHeightDeg()));
		ScreenProjection.Point corner = ScreenProjection.project(camera.add(f).add(basis[0].scale(tx)).add(basis[1].scale(ty)));
		if (corner == null || !corner.inFront()) {
			return viewfinder;
		}
		int w = Math.max(1, mc.getWindow().getGuiScaledWidth());
		int h = Math.max(1, mc.getWindow().getGuiScaledHeight());
		double limitX = 1.0 - 2.0 * SCREEN_MARGIN / w;
		double limitY = 1.0 - 2.0 * SCREEN_MARGIN / h;
		if (Math.abs(corner.x()) > limitX) {
			tx *= limitX / Math.abs(corner.x());
		}
		if (Math.abs(corner.y()) > limitY) {
			ty *= limitY / Math.abs(corner.y());
		}
		return new Viewfinder(Math.toDegrees(Math.atan(tx)), Math.toDegrees(Math.atan(ty)), viewfinder.range());
	}

	/**
	 * 뷰파인더 사각형의 화면 위치 {x0, y0, x1, y1} (GUI 픽셀). 보는 방향에서 좌우, 위아래로 정한 각도만큼 떨어진 방향을
	 * 화면 위치로 바꾼다. 아직 월드를 그리지 않았으면 화면 가운데 절반 크기.
	 */
	private static int[] viewfinderRect(HudCanvas canvas, LocalPlayer player) {
		int w = canvas.width();
		int h = canvas.height();
		Vec3 camera = ScreenProjection.camera();
		if (camera != null) {
			Vec3 look = player.getViewVector(1.0f).normalize();
			Vec3[] basis = Viewfinder.basis(look);
			Viewfinder shown = fitted != null ? fitted : viewfinder;
			double tx = Math.tan(Math.toRadians(shown.halfWidthDeg()));
			double ty = Math.tan(Math.toRadians(shown.halfHeightDeg()));
			ScreenProjection.Point corner = ScreenProjection.project(
					camera.add(look).add(basis[0].scale(tx)).add(basis[1].scale(ty)));
			if (corner != null && corner.inFront()) {
				int hx = (int) Math.round(Math.abs(corner.x()) * w / 2.0);
				int hy = (int) Math.round(Math.abs(corner.y()) * h / 2.0);
				hx = Math.min(hx, w / 2 - SCREEN_MARGIN);
				hy = Math.min(hy, h / 2 - SCREEN_MARGIN);
				return new int[] {w / 2 - hx, h / 2 - hy, w / 2 + hx, h / 2 + hy};
			}
		}
		return new int[] {w / 4, h / 4, w * 3 / 4, h * 3 / 4};
	}

	private static void drawFlash(HudCanvas canvas) {
		Minecraft mc = Minecraft.getInstance();
		if (flashStart < 0 || mc.level == null) {
			return;
		}
		double age = mc.level.getGameTime() - flashStart + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		if (age >= FLASH_TICKS || age < 0) {
			flashStart = -1;
			return;
		}
		double t = age / FLASH_TICKS;
		int alpha = (int) Math.round(255 * (1.0 - t) * (1.0 - t));
		canvas.fill(0, 0, canvas.width(), canvas.height(), (alpha << 24) | 0xFFFFFF);
	}
}

package com.touhoumod.client.hud;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.SidearmInput;
import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.fx.GunEffects;
import com.touhoumod.client.fx.StatusMarkersClient;
import com.touhoumod.client.level.LevelClientState;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import com.touhoumod.network.GunHitPayload;
import com.touhoumod.network.GunStatePayload;
import com.touhoumod.network.PlayerStatusPayload;
import com.touhoumod.skill.gun.GunCrosshair;
import com.touhoumod.skill.gun.GunSkill;
import com.touhoumod.skill.gun.GunSpec;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;

import java.util.ArrayList;
import java.util.List;

/**
 * 총 캐릭터의 조준점 ({@link GunCrosshair}). 그 캐릭터를 고른 플레이어 본인 화면에서만 바닐라 조준점 대신 그리고,
 * 다른 캐릭터를 고르면 원래대로 돌아간다 (하타테 조준선과 같은 {@link HudRender#replaceCrosshairWhen} 사용).
 *
 * <ul>
 *   <li><b>평소</b>: 가운데 점 + 상하좌우 선 4개 (흰색, 검은 테두리). 선 안쪽 간격 = 실제 탄퍼짐을 지금 시야각
 *       (달리기 등으로 바뀐 것 포함)과 화면 크기로 환산한 거리라서, 설정이 달라도 총알이 그 안으로 간다.
 *       쏘는 동안 선이 살짝 벌어졌다가 멈추면 부드럽게 돌아온다 (연출일 뿐, 실제 탄퍼짐은 그대로).</li>
 *   <li><b>적중</b>: 서버가 알려 주면({@link GunHitPayload}) 둘레에 작은 X자, 처치하면 빨간색.</li>
 *   <li><b>장전 중</b>: 선 대신 점 둘레로 동그란 진행 표시가 차오른다.</li>
 *   <li><b>궁극기 중</b>: 효과가 걸려 있는 동안 화려한 조준점 (점, 빛나는 원 = 탄퍼짐, 원 위 고리, 좌우 빛 조각 날개,
 *       원 둘레 남은 탄 게이지). 바뀔 때 날개가 펼쳐지고, 끝나거나 죽으면(효과가 지워짐) 접히며 돌아온다.</li>
 *   <li>3인칭, 관전, 카메라 연출 중, 디버그 3D 조준점일 때는 바닐라 규칙대로 (그리지 않거나 바닐라가 그림).
 *       UI 숨김(F1) 중에는 화면 표시 전체가 그려지지 않는다.</li>
 *   <li>평타 공격 게이지는 조준점이 차지하는 범위 바로 아래에 겹치지 않게 그린다.</li>
 * </ul>
 */
public final class GunCrosshairHud {
	private static final double TAU = Math.PI * 2.0;
	/** 바닐라 공격 게이지 위치 (화면 가운데에서 아래로). */
	private static final double VANILLA_INDICATOR_OFFSET = 9.0;
	/** 조준점과 공격 게이지 사이 여백. */
	private static final double INDICATOR_MARGIN = 3.0;
	/** 원, 고리를 그리는 조각 수. */
	private static final int CIRCLE_SEGMENTS = 40;
	/** 날개 조각 하나를 나누는 마디 수. */
	private static final int SHARD_STEPS = 14;
	/** 접혀 있을 때 날개 조각 각도 (도, 아래로 모임). */
	private static final double FOLDED_ANGLE = -70.0;

	private record Entry(String characterId, GunSkill gun, GunCrosshair style, Holder<MobEffect> ultimate,
			GunSkill sidearm) {
	}

	private static final List<Entry> ENTRIES = new ArrayList<>();

	private static Entry active;
	private static double lastFrame = -1.0;
	private static int seenShots;
	/** 쏘는 동안 벌어지는 정도 (0~1)와 화면에 보이는 값 (부드럽게 따라감). */
	private static double kick;
	private static double shownKick;
	private static double lastShotAt = -100.0;
	private static int seenOffhandShots;
	/** 왼손 권총 조준점이 벌어진 정도 (0~1). */
	private static double offhandKick;
	private static double hitAt = -100.0;
	private static boolean hitKill;
	/** 궁극기 조준점으로 바뀐 정도 (0 = 평소, 1 = 궁극기). */
	private static double ult;

	private GunCrosshairHud() {
	}

	/**
	 * 캐릭터의 총 조준점을 등록한다.
	 *
	 * @param characterId 캐릭터 id (이 캐릭터를 고른 동안 바뀜)
	 * @param gun         탄퍼짐을 읽을 총
	 * @param style       조준점 모습
	 * @param ultimate    걸려 있는 동안 궁극기 조준점으로 바꾸는 효과 (없으면 null)
	 */
	public static void register(String characterId, GunSkill gun, GunCrosshair style, Holder<MobEffect> ultimate) {
		register(characterId, gun, style, ultimate, null);
	}

	/** @param sidearm 왼손 권총 (탄퍼짐을 읽음, 없으면 null) */
	public static void register(String characterId, GunSkill gun, GunCrosshair style, Holder<MobEffect> ultimate,
			GunSkill sidearm) {
		if (ENTRIES.isEmpty()) {
			HudRender.replaceCrosshairWhen(GunCrosshairHud::custom, GunCrosshairHud::draw);
			ClientPlayNetworking.registerGlobalReceiver(GunHitPayload.TYPE, (payload, context) -> {
				hitAt = now();
				hitKill = payload.kill();
			});
			ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(GunCrosshairHud::reset));
		}
		ENTRIES.add(new Entry(characterId, gun, style, ultimate, sidearm));
	}

	private static void reset() {
		active = null;
		kick = 0.0;
		shownKick = 0.0;
		offhandKick = 0.0;
		seenOffhandShots = GunEffects.myOffhandShotCount();
		ult = 0.0;
		hitAt = -100.0;
		lastShotAt = -100.0;
		seenShots = GunEffects.myShotCount();
	}

	private static double now() {
		return System.nanoTime() / 1.0E9;
	}

	private static boolean custom() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		active = null;
		if (player == null || CameraControl.isDetached() || !mc.options.getCameraType().isFirstPerson()
				|| player.isSpectator()
				|| mc.debugEntries.isCurrentlyEnabled(DebugScreenEntries.THREE_DIMENSIONAL_CROSSHAIR)) {
			return false;
		}
		PlayerStatusPayload.Entry status = LevelClientState.status(player.getUUID());
		if (status == null) {
			return false;
		}
		for (Entry entry : ENTRIES) {
			// 상태의 캐릭터는 "touhoumod:exia"처럼 네임스페이스가 붙은 id
			if (TouhouMod.id(entry.characterId()).toString().equals(status.character())) {
				active = entry;
				return true;
			}
		}
		return false;
	}

	// ===================== 그리기 =====================

	private static void draw(HudCanvas canvas) {
		Entry entry = active;
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (entry == null || player == null) {
			return;
		}
		GunCrosshair style = entry.style();
		double t = now();
		double dt = lastFrame < 0.0 ? 0.0 : Math.max(0.0, Math.min(0.1, t - lastFrame));
		lastFrame = t;

		// 쏜 만큼 벌어지고, 멈추면 돌아온다 (보이는 값은 부드럽게 따라감)
		int shots = GunEffects.myShotCount();
		int fresh = Math.max(0, shots - seenShots);
		seenShots = shots;
		GunCrosshair.Normal n = style.normal();
		if (fresh > 0) {
			kick = Math.min(1.0, kick + fresh * n.kickPerShot());
			lastShotAt = t;
		} else {
			kick = Math.max(0.0, kick - n.kickRecover() * dt);
		}
		shownKick += (kick - shownKick) * (1.0 - Math.exp(-dt * 25.0));

		GunCrosshair.Ultimate u = style.ultimate();
		boolean ultOn = u != null && entry.ultimate() != null && player.isAlive()
				&& StatusMarkersClient.holders(entry.ultimate()).contains(player.getId());
		double step = u == null ? 1.0 : dt / Math.max(0.01, u.transitionSeconds());
		ult = Math.max(0.0, Math.min(1.0, ult + (ultOn ? step : -step)));

		// 실제 탄퍼짐 → 화면 거리: 사거리 끝에서 반폭 / 사거리 = 각도의 tan, 화면 반높이 = tan(세로 시야각 / 2)
		GunSpec spec = entry.gun().spec();
		double fov = Math.toRadians(mc.gameRenderer.mainCamera().getFov());
		double pxPerTan = canvas.height() / 2.0 / Math.tan(fov / 2.0);
		double spreadX = pxPerTan * spec.spreadWidth() / 2.0 / spec.range();
		double spreadY = pxPerTan * spec.spreadHeight() / 2.0 / spec.range();

		double cx = canvas.width() / 2.0;
		double cy = canvas.height() / 2.0;
		GunStatePayload state = GunEffects.state();
		double normalAlpha = 1.0 - smooth(ult);
		double bottom = 0.0;
		if (style.ring() != null) {
			double inner = 0.0;
			if (style.sidearm() != null && entry.sidearm() != null && SidearmInput.active(player)) {
				GunSpec pistol = entry.sidearm().spec();
				inner = drawSidearm(canvas, style, cx, cy, pxPerTan * pistol.spreadWidth() / 2.0 / pistol.range(), dt);
			}
			bottom = drawRing(canvas, style, state, cx, cy, spreadX, inner);
		} else if (style.crystal() != null) {
			bottom = drawCrystal(canvas, style, state, cx, cy, spreadX, spreadY);
		} else if (normalAlpha > 0.01) {
			bottom = drawNormal(canvas, style, state, cx, cy, spreadX, spreadY, normalAlpha);
		}
		if (ult > 0.0 && u != null) {
			bottom = Math.max(bottom, drawUltimate(canvas, style, u, state, cx, cy, Math.max(spreadX, spreadY), t));
		}
		bottom = Math.max(bottom, drawHit(canvas, style, cx, cy, t));
		canvas.attackIndicator((int) Math.ceil(cy + Math.max(VANILLA_INDICATOR_OFFSET, bottom + INDICATOR_MARGIN)));
	}

	/** 평소 조준점 (장전 중이면 선 대신 진행 표시). @return 가운데에서 아래로 차지하는 거리 */
	private static double drawNormal(HudCanvas canvas, GunCrosshair style, GunStatePayload state, double cx,
			double cy, double spreadX, double spreadY, double alpha) {
		GunCrosshair.Normal n = style.normal();
		GunCrosshair.Reload r = style.reload();
		boolean reloading = state.visible() && state.reloading();
		double a = n.alpha() * alpha;
		double o = n.outline();
		double kickPx = shownKick * n.kick();
		double gapX = Math.max(n.minGap(), spreadX) + kickPx;
		double gapY = Math.max(n.minGap(), spreadY) + kickPx;
		double len = n.lineLength();
		double lw = n.lineWidth();
		// 테두리를 모두 먼저 그리고 흰 부분을 위에 (테두리가 다른 선을 덮지 않게)
		for (int pass = 0; pass < 2; pass++) {
			boolean edge = pass == 0;
			int rgb = edge ? n.outlineColor() : n.color();
			double grow = edge ? o * 2.0 : 0.0;
			double pa = edge ? a * 0.85 : a;
			canvas.rect(cx, cy, n.dotSize() + grow, n.dotSize() + grow, 0.0, argb(rgb, pa));
			if (reloading) {
				double progress = Math.max(0.0, Math.min(1.0, state.reloadProgress()));
				if (edge) {
					ring(canvas, cx, cy, r.radius(), r.width() + grow, 0.0, 1.0, n.outlineColor(), pa);
				} else {
					ring(canvas, cx, cy, r.radius(), r.width(), progress, 1.0, r.trackColor(), a * r.trackAlpha());
					ring(canvas, cx, cy, r.radius(), r.width(), 0.0, progress, r.color(), a);
				}
			} else {
				canvas.rect(cx + gapX + len / 2.0, cy, len + grow, lw + grow, 0.0, argb(rgb, pa));
				canvas.rect(cx - gapX - len / 2.0, cy, len + grow, lw + grow, 0.0, argb(rgb, pa));
				canvas.rect(cx, cy + gapY + len / 2.0, lw + grow, len + grow, 0.0, argb(rgb, pa));
				canvas.rect(cx, cy - gapY - len / 2.0, lw + grow, len + grow, 0.0, argb(rgb, pa));
			}
		}
		return reloading ? r.radius() + r.width() / 2.0 + o : gapY + len + o;
	}

	/** 저격총 조준점 (장전 중이면 고리가 차오름). @return 가운데에서 아래로 차지하는 거리 */
	private static double drawCrystal(HudCanvas canvas, GunCrosshair style, GunStatePayload state, double cx,
			double cy, double spreadX, double spreadY) {
		GunCrosshair.Crystal c = style.crystal();
		double minGap = style.normal().minGap();
		double kick = smooth(shownKick) * c.kick();
		double gapX = Math.max(minGap, spreadX) + kick;
		double gapY = Math.max(minGap, spreadY) + kick;
		double radius = Math.max(gapX, gapY) + c.length() * 0.35;
		boolean reloading = state.visible() && state.reloading();
		if (reloading) {
			double progress = Math.max(0.0, Math.min(1.0, state.reloadProgress()));
			ring(canvas, cx, cy, radius, c.arcWidth(), progress, 1.0, c.color(), style.reload().trackAlpha());
			ring(canvas, cx, cy, radius, c.arcWidth() * 3.5, 0.0, progress, c.glowColor(), 0.3);
			ring(canvas, cx, cy, radius, c.arcWidth() * 1.3, 0.0, progress, c.color(), 1.0);
		} else {
			double half = c.arc() / 720.0;
			for (double at = 0.125; at < 1.0; at += 0.25) {
				ring(canvas, cx, cy, radius, c.arcWidth() * 3.0, at - half, at + half, c.glowColor(), c.arcAlpha() * 0.35);
				ring(canvas, cx, cy, radius, c.arcWidth(), at - half, at + half, c.glowColor(), c.arcAlpha());
			}
			double down = c.length() * 1.5;
			for (int pass = 0; pass < 3; pass++) { // 어두운 테두리 → 분홍 빛 → 하얀 조각
				double grow = pass == 0 ? 1.4 : pass == 1 ? 0.8 : 0.0;
				int argb = pass == 0 ? argb(style.normal().outlineColor(), 0.45)
						: pass == 1 ? argb(c.glowColor(), 0.9) : argb(c.color(), 1.0);
				crystal(canvas, cx, cy, 1, 0, gapX, c.length(), c.width(), grow, argb);
				crystal(canvas, cx, cy, -1, 0, gapX, c.length(), c.width(), grow, argb);
				crystal(canvas, cx, cy, 0, -1, gapY, c.length(), c.width(), grow, argb);
				crystal(canvas, cx, cy, 0, 1, gapY, down, c.width(), grow, argb);
			}
		}
		double dot = c.dotSize();
		canvas.rect(cx, cy, dot + 1.6, dot + 1.6, Math.PI / 4.0, argb(style.normal().outlineColor(), 0.45));
		canvas.rect(cx, cy, dot + 0.9, dot + 0.9, Math.PI / 4.0, argb(c.glowColor(), 0.95));
		canvas.rect(cx, cy, dot, dot, Math.PI / 4.0, argb(c.color(), 1.0));
		return reloading ? radius + c.arcWidth() : gapY + c.length() * 1.5;
	}

	/** (dx, dy) 쪽으로 뻗은 뾰족한 조각: 안쪽 1/4에서 가장 굵고 바깥 끝으로 길게 가늘어진다. grow = 둘레로 키우는 두께. */
	private static void crystal(HudCanvas canvas, double cx, double cy, int dx, int dy, double from, double length,
			double width, double grow, int argb) {
		int steps = 12;
		double start = from - grow / 2.0;
		double size = length + grow;
		double angle = dy == 0 ? 0.0 : Math.PI / 2.0;
		for (int i = 0; i < steps; i++) {
			double k = (i + 0.5) / steps;
			double thick = (k < 0.25 ? k / 0.25 : (1.0 - k) / 0.75) * width + grow;
			double at = start + size * k;
			canvas.rect(cx + dx * at, cy + dy * at, size / steps, thick, angle, argb);
		}
	}

	/** 산탄총 조준점 (장전 중이면 고리가 차오름). inner = 안쪽에 비워 둘 반지름. @return 가운데에서 아래로 차지하는 거리 */
	private static double drawRing(HudCanvas canvas, GunCrosshair style, GunStatePayload state, double cx, double cy,
			double spreadX, double inner) {
		GunCrosshair.Ring r = style.ring();
		double o = style.normal().outline() * 2.0;
		int outline = style.normal().outlineColor();
		double radius = Math.max(r.radius(), inner) + shownKick * r.kick();
		if (state.visible() && state.reloading()) {
			double progress = Math.max(0.0, Math.min(1.0, state.reloadProgress()));
			ring(canvas, cx, cy, radius, r.width() + o, 0.0, 1.0, outline, 0.5);
			ring(canvas, cx, cy, radius, r.width(), progress, 1.0, r.color(), style.reload().trackAlpha());
			ring(canvas, cx, cy, radius, r.glowWidth(), 0.0, progress, r.glowColor(), 0.35);
			ring(canvas, cx, cy, radius, r.width(), 0.0, progress, r.color(), 1.0);
		} else {
			double half = r.arc() / 8.0;
			arcs(canvas, cx, cy, radius, r.glowWidth(), half, r.glowColor(), 0.35);
			arcs(canvas, cx, cy, radius, r.width() + o, half, outline, 0.55);
			arcs(canvas, cx, cy, radius, r.width(), half, r.color(), 1.0);
		}
		// 산탄이 벌어지는 양 끝
		double reach = Math.max(spreadX, radius + r.glowWidth() * 2.0);
		double bracket = r.bracketDegrees() / 720.0;
		for (double at = 0.25; at < 1.0; at += 0.5) {
			ring(canvas, cx, cy, reach, r.width() + o, at - bracket, at + bracket, outline, r.bracketAlpha() * 0.5);
			ring(canvas, cx, cy, reach, r.width(), at - bracket, at + bracket, r.color(), r.bracketAlpha());
		}
		double dot = r.dotSize();
		canvas.rect(cx, cy, dot + o, dot + o, Math.PI / 4.0, argb(outline, 0.85));
		canvas.rect(cx, cy, dot, dot, Math.PI / 4.0, argb(r.color(), 1.0));
		return radius + r.width() / 2.0 + o;
	}

	/** 위, 오른쪽, 아래, 왼쪽의 고리 조각 4개. half = 조각 반 길이 (한 바퀴 비율). */
	private static void arcs(HudCanvas canvas, double cx, double cy, double radius, double width, double half, int rgb,
			double alpha) {
		ring(canvas, cx, cy, radius, width, 0.0, half, rgb, alpha);
		ring(canvas, cx, cy, radius, width, 1.0 - half, 1.0, rgb, alpha);
		for (double at = 0.25; at < 1.0; at += 0.25) {
			ring(canvas, cx, cy, radius, width, at - half, at + half, rgb, alpha);
		}
	}

	/** 왼손 권총 조준점 (네모 모서리 4개). @return 이 조준점을 감싸는 반지름 */
	private static double drawSidearm(HudCanvas canvas, GunCrosshair style, double cx, double cy, double spread,
			double dt) {
		GunCrosshair.Sidearm s = style.sidearm();
		int shots = GunEffects.myOffhandShotCount();
		offhandKick = shots != seenOffhandShots ? 1.0 : Math.max(0.0, offhandKick - dt * 4.0);
		seenOffhandShots = shots;
		double rest = Math.max(s.minHalf(), spread);
		double half = rest + smooth(offhandKick) * s.kick();
		double o = style.normal().outline() * 2.0;
		GunStatePayload state = GunEffects.offhandState();
		int color = state.visible() && state.ammo() <= 0 ? s.emptyColor() : s.color();
		for (int pass = 0; pass < 2; pass++) {
			boolean edge = pass == 0;
			double grow = edge ? o : 0.0;
			int argb = edge ? argb(style.normal().outlineColor(), 0.7) : argb(color, 1.0);
			for (int x = -1; x <= 1; x += 2) {
				for (int y = -1; y <= 1; y += 2) {
					double in = (s.length() - s.width()) / 2.0;
					canvas.rect(cx + x * (half - in), cy + y * half, s.length() + grow, s.width() + grow, 0.0, argb);
					canvas.rect(cx + x * half, cy + y * (half - in), s.width() + grow, s.length() + grow, 0.0, argb);
				}
			}
		}
		return rest * Math.sqrt(2.0) + 3.0;
	}

	/** 적중 X자. @return 가운데에서 아래로 차지하는 거리 (안 보이면 0) */
	private static double drawHit(HudCanvas canvas, GunCrosshair style, double cx, double cy, double t) {
		GunCrosshair.Hit h = style.hit();
		double duration = hitKill ? h.killSeconds() : h.seconds();
		double k = (t - hitAt) / Math.max(0.01, duration);
		if (k < 0.0 || k >= 1.0) {
			return 0.0;
		}
		double a = 1.0 - k * k;
		double pop = 1.0 + 0.35 * Math.max(0.0, 1.0 - k * 6.0); // 뜨는 순간 살짝 크게
		double inner = h.inner() * pop;
		double len = h.length() * pop;
		double o = style.normal().outline();
		int color = hitKill ? h.killColor() : h.color();
		for (int pass = 0; pass < 2; pass++) {
			boolean edge = pass == 0;
			for (int i = 0; i < 4; i++) {
				double ang = Math.PI / 4.0 + i * Math.PI / 2.0;
				double d = inner + len / 2.0;
				canvas.rect(cx + Math.cos(ang) * d, cy + Math.sin(ang) * d, len + (edge ? o * 2.0 : 0.0),
						h.width() + (edge ? o * 2.0 : 0.0), ang,
						argb(edge ? style.normal().outlineColor() : color, edge ? a * 0.85 : a));
			}
		}
		return (inner + len) * Math.sin(Math.PI / 4.0) + o;
	}

	/** 궁극기 조준점. @return 가운데에서 아래로 차지하는 거리 */
	private static double drawUltimate(HudCanvas canvas, GunCrosshair style, GunCrosshair.Ultimate u,
			GunStatePayload state, double cx, double cy, double spread, double t) {
		double show = smooth(Math.min(1.0, ult * 1.6)); // 원, 점은 날개보다 조금 먼저 나타난다
		double radius = Math.max(u.minRadius(), spread);
		double hitFlash = Math.max(0.0, 1.0 - (t - hitAt) / Math.max(0.01, u.hitFlashSeconds()));
		int ringColor = mix(u.color(), u.hitColor(), hitFlash);
		int glowColor = mix(u.glowColor(), u.hitColor(), hitFlash);
		int outline = style.normal().outlineColor();
		double o = style.normal().outline();
		double bottom = radius + u.ringWidth();

		// 빛나는 원 (안쪽은 비움): 번지는 빛 → 어두운 테두리 → 하얀 원
		ring(canvas, cx, cy, radius, u.glowWidth(), 0.0, 1.0, glowColor, show * (0.14 + 0.3 * hitFlash));
		ring(canvas, cx, cy, radius, u.glowWidth() * 0.5, 0.0, 1.0, glowColor, show * (0.22 + 0.35 * hitFlash));
		ring(canvas, cx, cy, radius, u.ringWidth() + o * 2.0, 0.0, 1.0, outline, show * 0.35);
		ring(canvas, cx, cy, radius, u.ringWidth(), 0.0, 1.0, ringColor, show);

		// 가운데 점
		canvas.rect(cx, cy, u.dotSize() + o * 2.0, u.dotSize() + o * 2.0, 0.0, argb(outline, show * 0.85));
		canvas.rect(cx, cy, u.dotSize(), u.dotSize(), 0.0, argb(u.color(), show));

		// 남은 탄 게이지: 원 바깥을 따라 위에서부터 시계 방향, 쏠수록 줄어든다
		GunCrosshair.Ammo am = u.ammo();
		if (state.visible() && state.capacity() > 0) {
			double gr = radius + u.ringWidth() / 2.0 + am.offset() + am.width() / 2.0;
			double fraction = Math.max(0.0, Math.min(1.0, (double) state.ammo() / state.capacity())) * show;
			int gaugeColor = state.ammo() <= am.lowAmmo() ? am.lowColor() : am.color();
			ring(canvas, cx, cy, gr, am.width() + o * 2.0, 0.0, 1.0, outline, show * 0.4);
			ring(canvas, cx, cy, gr, am.width(), fraction, 1.0, am.color(), show * am.trackAlpha());
			ring(canvas, cx, cy, gr, am.width(), 0.0, fraction, gaugeColor, show);
			bottom = gr + am.width() / 2.0 + o;
		}

		// 원 위에 떠 있는 얇은 고리 (나타날 때 살짝 내려앉음)
		GunCrosshair.Halo halo = u.halo();
		double rx = radius * halo.radius();
		double hy = cy - radius - halo.lift() - (1.0 - show) * 3.0;
		ellipse(canvas, cx, hy, rx, rx * halo.flatten(), halo.width() + o * 2.0, outline, show * halo.alpha() * 0.4);
		ellipse(canvas, cx, hy, rx, rx * halo.flatten(), halo.width(), u.color(), show * halo.alpha());

		// 좌우 날개
		bottom = Math.max(bottom, drawWings(canvas, u, cx, cy, radius, t, canvas.width()));
		return bottom;
	}

	/** 좌우 빛 조각 날개 (부채꼴, 펼쳐지고 접힘, 쏠 때 끝이 밝아지며 떨림). @return 가운데에서 아래로 차지하는 거리 */
	private static double drawWings(HudCanvas canvas, GunCrosshair.Ultimate u, double cx, double cy, double radius,
			double t, int screenWidth) {
		GunCrosshair.Wings w = u.wings();
		int count = Math.max(1, w.shards());
		double start = radius + u.glowWidth() / 2.0 + w.gap();
		double shot = Math.max(0.0, 1.0 - (t - lastShotAt) / Math.max(0.01, w.shotFlashSeconds()));

		double[] angles = new double[count];
		double[] lengths = new double[count];
		double reach = 0.0;
		for (int i = 0; i < count; i++) {
			double s = count == 1 ? 0.5 : (double) i / (count - 1);
			angles[i] = w.angleFrom() + (w.angleTo() - w.angleFrom()) * s + Math.sin(i * 2.3 + 0.7) * 3.0;
			// 가운데보다 조금 위쪽 조각이 가장 길다 (날개처럼)
			double profile = Math.max(0.0, 1.0 - Math.abs(s - 0.6) / 0.6);
			lengths[i] = (w.lengthFrom() + (w.lengthTo() - w.lengthFrom()) * profile) * (0.92 + 0.16 * hash(i));
			reach = Math.max(reach, start + lengths[i] * Math.cos(Math.toRadians(angles[i])));
		}
		// 날개를 포함한 전체 폭이 화면 폭 비율을 넘지 않게 날개 길이를 줄인다
		double maxHalf = screenWidth * u.maxScreenWidth() / 2.0;
		double fit = reach > maxHalf ? Math.max(0.2, (maxHalf - start) / Math.max(1.0E-3, reach - start)) : 1.0;

		double bottom = 0.0;
		for (int pass = 0; pass < 2; pass++) {
			boolean glow = pass == 0;
			for (int side = -1; side <= 1; side += 2) {
				for (int i = 0; i < count; i++) {
					double s = count == 1 ? 0.5 : (double) i / (count - 1);
					// 가운데 조각부터 바깥 조각 순서로 조금씩 늦게 펼쳐진다
					double delay = 0.3 * Math.abs(s - 0.5) * 2.0;
					double k = Math.max(0.0, Math.min(1.0, (ult - delay) / (1.0 - delay)));
					if (k <= 0.0) {
						continue;
					}
					double open = easeOutBack(k);
					double appear = Math.min(1.0, k * 3.0);
					double jitter = shot * w.jitter() * Math.sin(t * 95.0 + i * 1.9 + side) / Math.max(1.0, lengths[i]); // 떨림 0이면 안 떨림
					// 펼쳐진 동안 천천히 위아래로 파닥임 (바깥쪽 조각일수록 조금 더, 날개 끝이 살짝 늦게 따라옴)
					double flap = w.flapSeconds() > 0.0
							? Math.sin(TAU * t / w.flapSeconds() - s * 0.6) * w.flapDegrees() * (0.6 + 0.4 * s) * k
							: 0.0;
					double ang = Math.toRadians(FOLDED_ANGLE + (angles[i] - FOLDED_ANGLE) * open + flap) + jitter;
					double len = lengths[i] * fit * (0.2 + 0.8 * open);
					double dx = side * Math.cos(ang);
					double dy = -Math.sin(ang);
					double x0 = cx + dx * start;
					double y0 = cy + dy * start;
					shard(canvas, x0, y0, dx, dy, len, w, u, glow, appear, shot);
					if (!glow) {
						// 공격 게이지가 파닥임 따라 흔들리지 않게 파닥이지 않은 모양으로 잰다 (아래쪽 끝 + 파닥임 여유)
						double still = -Math.sin(ang - Math.toRadians(flap) - jitter);
						bottom = Math.max(bottom, Math.max(still * start, still * (start + len) + len * Math.sin(Math.toRadians(w.flapDegrees()))));
					}
				}
			}
		}
		return bottom;
	}

	/** 길고 뾰족한 빛 조각 하나: 뿌리 쪽에서 굵어졌다가 끝으로 갈수록 가늘어진다. */
	private static void shard(HudCanvas canvas, double x0, double y0, double dx, double dy, double length,
			GunCrosshair.Wings w, GunCrosshair.Ultimate u, boolean glow, double appear, double shot) {
		double angle = Math.atan2(dy, dx);
		double seg = length / SHARD_STEPS;
		for (int j = 0; j < SHARD_STEPS; j++) {
			double m = (j + 0.5) / SHARD_STEPS;
			double profile = m < 0.28 ? 0.4 + 0.6 * (m / 0.28) : Math.pow((1.0 - m) / 0.72, 0.85);
			double width = Math.max(0.25, w.width() * profile);
			double px = x0 + dx * seg * (j + 0.5);
			double py = y0 + dy * seg * (j + 0.5);
			if (glow) {
				canvas.rect(px, py, seg * 1.02, width * 1.8 + 0.8, angle,
						argb(u.glowColor(), w.glowAlpha() * appear * (1.0 + shot * 0.8)));
			} else {
				double tip = Math.max(0.0, (m - 0.55) / 0.45); // 끝 쪽일수록 쏠 때 더 밝아짐
				double a = Math.min(1.0, w.alpha() * appear * (1.0 + shot * tip * 0.8));
				canvas.rect(px, py, seg * 1.02, width, angle, argb(u.color(), a));
			}
		}
	}

	// ===================== 도형 =====================

	/** 원 (위에서부터 시계 방향으로 from ~ to 비율 구간만). */
	private static void ring(HudCanvas canvas, double cx, double cy, double radius, double width, double from,
			double to, int rgb, double alpha) {
		if (to <= from || alpha <= 0.005 || radius <= 0.0) {
			return;
		}
		int argb = argb(rgb, alpha);
		double segLen = TAU * radius / CIRCLE_SEGMENTS;
		for (int i = 0; i < CIRCLE_SEGMENTS; i++) {
			double s0 = (double) i / CIRCLE_SEGMENTS;
			double s1 = (double) (i + 1) / CIRCLE_SEGMENTS;
			double a0 = Math.max(s0, from);
			double a1 = Math.min(s1, to);
			if (a1 <= a0) {
				continue;
			}
			double mid = (a0 + a1) / 2.0;
			double ang = -Math.PI / 2.0 + mid * TAU;
			double part = (a1 - a0) * CIRCLE_SEGMENTS;
			canvas.rect(cx + Math.cos(ang) * radius, cy + Math.sin(ang) * radius, segLen * part * 1.04, width,
					ang + Math.PI / 2.0, argb);
		}
	}

	/** 납작한 타원 테두리. */
	private static void ellipse(HudCanvas canvas, double cx, double cy, double rx, double ry, double width, int rgb,
			double alpha) {
		if (alpha <= 0.005 || rx <= 0.0) {
			return;
		}
		int argb = argb(rgb, alpha);
		double px = cx + rx;
		double py = cy;
		for (int i = 1; i <= CIRCLE_SEGMENTS; i++) {
			double ang = TAU * i / CIRCLE_SEGMENTS;
			double x = cx + Math.cos(ang) * rx;
			double y = cy + Math.sin(ang) * ry;
			double len = Math.hypot(x - px, y - py);
			canvas.rect((x + px) / 2.0, (y + py) / 2.0, len * 1.06, width, Math.atan2(y - py, x - px), argb);
			px = x;
			py = y;
		}
	}

	// ===================== 계산 =====================

	private static int argb(int rgb, double alpha) {
		int a = (int) Math.round(Math.max(0.0, Math.min(1.0, alpha)) * 255.0);
		return (a << 24) | (rgb & 0xFFFFFF);
	}

	private static int mix(int from, int to, double k) {
		k = Math.max(0.0, Math.min(1.0, k));
		int r = (int) Math.round(((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * k);
		int g = (int) Math.round(((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * k);
		int b = (int) Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * k);
		return (r << 16) | (g << 8) | b;
	}

	private static double smooth(double x) {
		x = Math.max(0.0, Math.min(1.0, x));
		return x * x * (3.0 - 2.0 * x);
	}

	private static double easeOutBack(double x) {
		double c1 = 1.70158;
		double c3 = c1 + 1.0;
		return 1.0 + c3 * Math.pow(x - 1.0, 3) + c1 * Math.pow(x - 1.0, 2);
	}

	/** 조각마다 고정된 0~1 값 (길이를 조금씩 다르게). */
	private static double hash(int i) {
		double v = Math.sin(i * 12.9898 + 78.233) * 43758.5453;
		return v - Math.floor(v);
	}
}

package com.touhoumod.client.status;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.skill.GazeCurseSkill;
import com.touhoumod.skill.fx.GazeEyeVisual;
import com.touhoumod.util.Ticks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * 무의식의 시선(코이시 궁극기)을 당한 본인 화면 연출 ({@link GazeEyeVisual}).
 * <ul>
 *   <li>처음 {@link GazeEyeVisual#screenEyeSeconds()}초: 화면 가운데에 큰 검은 눈이 번쩍 떠졌다가 감기며 사라진다.</li>
 *   <li>그 뒤 효과가 끝날 때까지: 화면 가장자리가 살짝 보라색으로 어두워진다 (끝나기 직전에 서서히 걷힌다).</li>
 * </ul>
 */
public final class GazeScreenHud {
	/** 가장자리 어둠을 나누는 띠 수 (많을수록 부드럽다). */
	private static final int VIGNETTE_BANDS = 20;
	/** 끝나기 전 가장자리 어둠이 걷히는 시간 (틱). */
	private static final int VIGNETTE_FADE_OUT_TICKS = 10;

	/** 이번에 효과가 걸린 게임 시간 (없으면 NaN). */
	private static double startTime = Double.NaN;

	private GazeScreenHud() {
	}

	public static void register() {
		HudRender.register(TouhouMod.id("gaze_screen"), GazeScreenHud::render);
	}

	private static void render(HudCanvas canvas) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		GazeEyeVisual v = GazeCurseSkill.eyeVisual();
		MobEffectInstance effect = player == null ? null : player.getEffect(ModEffects.UNCONSCIOUS_GAZE);
		if (v == null || effect == null || mc.level == null) {
			startTime = Double.NaN;
			return;
		}
		double now = mc.level.getGameTime() + canvas.partialTick();
		if (Double.isNaN(startTime)) {
			startTime = now;
		}
		double age = (now - startTime) / Ticks.PER_SECOND;
		double eyeSeconds = Math.max(0.05, v.screenEyeSeconds());

		// 가장자리: 눈이 사라질 무렵부터 서서히 들어오고, 끝나기 직전에 걷힌다
		double fadeIn = Mth.clamp((age - eyeSeconds * 0.6) / 0.3, 0.0, 1.0);
		double fadeOut = Mth.clamp((effect.getDuration() - canvas.partialTick()) / VIGNETTE_FADE_OUT_TICKS, 0.0, 1.0);
		float vignette = (float) (v.vignetteAlpha() * fadeIn * fadeOut);
		if (vignette > 0.005f) {
			drawVignette(canvas, v, vignette);
		}

		if (age < eyeSeconds) {
			double k = age / eyeSeconds;
			// 처음 30%에 번쩍 떠지고, 잠깐 머문 뒤 마지막 40%에 감긴다
			double open = k < 0.3 ? 1.0 - Math.pow(1.0 - k / 0.3, 3) : k < 0.6 ? 1.0 : 1.0 - (k - 0.6) / 0.4;
			float alpha = (float) Mth.clamp(k < 0.6 ? 1.0 : 1.0 - (k - 0.6) / 0.4 * 0.7, 0.0, 1.0);
			drawEye(canvas, v, Mth.clamp(open, 0.0, 1.0), alpha);
		}
	}

	/** 화면 네 가장자리를 안쪽으로 갈수록 옅어지는 띠로 덮는다. */
	private static void drawVignette(HudCanvas canvas, GazeEyeVisual v, float maxAlpha) {
		int w = canvas.width();
		int h = canvas.height();
		double total = Math.min(w, h) * v.vignetteSize();
		for (int k = 0; k < VIGNETTE_BANDS; k++) {
			int inner = (int) Math.round(total * (k + 1) / VIGNETTE_BANDS);
			int outer = (int) Math.round(total * k / VIGNETTE_BANDS);
			if (inner <= outer) {
				continue;
			}
			double fall = 1.0 - (double) k / VIGNETTE_BANDS;
			int argb = argb(v.vignetteColor(), (float) (maxAlpha * fall * fall / 2.0)); // 띠가 겹치는 만큼 나눔
			canvas.fill(0, outer, w, inner, argb);
			canvas.fill(0, h - inner, w, h - outer, argb);
			canvas.fill(outer, inner, inner, h - inner, argb);
			canvas.fill(w - inner, inner, w - outer, h - inner, argb);
		}
	}

	/** 화면 가운데 큰 눈: 보라 테두리 아몬드 안에 검은 눈, 그 안에 어두운 보라 눈동자 둘레와 검은 눈동자. */
	private static void drawEye(HudCanvas canvas, GazeEyeVisual v, double open, float alpha) {
		int cx = canvas.width() / 2;
		int cy = canvas.height() / 2;
		double halfW = canvas.width() * v.screenEyeSize() * 0.5;
		double halfH = halfW * (v.height() / v.width()) * open;
		double rim = Math.max(2.0, halfW * 0.05);
		int rimColor = argb(v.rimColor(), alpha);
		int eyeColor = argb(v.eyeColor(), alpha);
		int irisColor = argb(v.irisColor(), alpha);
		int pupilColor = argb(v.pupilColor(), alpha);
		int highlight = argb(v.rimColor(), alpha * 0.8f);
		double outerH = halfH + rim;
		double outerW = halfW + rim;
		double irisR = (halfW * (v.height() / v.width())) * 0.8;
		double pupilR = irisR * 0.5;
		for (int y = (int) -Math.ceil(outerH); y <= Math.ceil(outerH); y++) {
			double row = y + 0.5;
			double[] outer = span(row, outerW, outerH);
			if (outer == null) {
				continue;
			}
			canvas.fill(cx + (int) Math.floor(outer[0]), cy + y, cx + (int) Math.ceil(outer[1]), cy + y + 1, rimColor);
			double[] inner = span(row, halfW, halfH);
			if (inner == null) {
				continue;
			}
			canvas.fill(cx + (int) Math.floor(inner[0]), cy + y, cx + (int) Math.ceil(inner[1]), cy + y + 1, eyeColor);
			fillCircleRow(canvas, cx, cy, y, row, irisR, inner, irisColor);
			fillCircleRow(canvas, cx, cy, y, row, pupilR, inner, pupilColor);
		}
		// 눈동자 위 작은 빛
		int hs = Math.max(2, (int) Math.round(pupilR * 0.35));
		int hx = cx + (int) Math.round(pupilR * 0.6);
		int hy = cy - (int) Math.round(pupilR * 0.6);
		double[] lid = span(hy - cy + 0.5, halfW, halfH);
		if (lid != null) {
			canvas.fill(hx, hy, hx + hs, hy + hs, highlight);
		}
	}

	/** 원(가운데 화면 중심, 반지름 r)의 한 줄을 아몬드 안쪽 구간에 맞춰 채운다. */
	private static void fillCircleRow(HudCanvas canvas, int cx, int cy, int y, double row, double r, double[] clip,
			int argb) {
		if (Math.abs(row) >= r) {
			return;
		}
		double half = Math.sqrt(r * r - row * row);
		double left = Math.max(-half, clip[0]);
		double right = Math.min(half, clip[1]);
		if (right > left) {
			canvas.fill(cx + (int) Math.floor(left), cy + y, cx + (int) Math.ceil(right), cy + y + 1, argb);
		}
	}

	/** 아몬드(너비 2·halfW, 높이 2·halfH)의 y줄 가로 구간 [왼쪽, 오른쪽]. 없으면 null. */
	private static double[] span(double y, double halfW, double halfH) {
		if (halfH <= 0.0 || Math.abs(y) >= halfH) {
			return null;
		}
		double t = Math.asin(Math.abs(y) / halfH) / Math.PI; // sin(πt) = |y|/halfH 인 t
		double x = (1.0 - 2.0 * t) * halfW;
		return new double[]{-x, x};
	}

	private static int argb(int rgb, float alpha) {
		int a = Math.round(Mth.clamp(alpha, 0f, 1f) * 255f);
		return (a << 24) | (rgb & 0xFFFFFF);
	}
}

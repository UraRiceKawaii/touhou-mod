package com.touhoumod.client.drive;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import net.minecraft.util.Mth;

/**
 * 휠체어로 빠르게 달릴 때 내 화면 가장자리에서 안쪽으로 스치는 빛줄기 (만화의 집중선). 빠를수록 진하고 길며,
 * 순간부스트 중에는 분홍빛으로 강해진다. 가운데는 비워 두어 앞을 가리지 않는다.
 */
public final class SpeedLinesHud {
	private static final int LINES = 56;
	/** 이 속도(최고 속도 비율)부터 보인다. */
	private static final double FROM = 0.6;
	/** 가운데를 비워 두는 반지름 (화면 반 대각선 비율). */
	private static final double CLEAR = 0.62;
	private static final int WHITE = 0xFFFFFF;
	private static final int PINK = 0xFFB4DC;

	/** 화면에 보이는 세기 (부드럽게 따라감). */
	private static double shown;
	private static double lastFrame = -1.0;

	private SpeedLinesHud() {
	}

	public static void register() {
		HudRender.registerBehind(TouhouMod.id("speed_lines"), SpeedLinesHud::draw);
	}

	private static void draw(HudCanvas canvas) {
		double now = System.nanoTime() / 1.0E9;
		double dt = lastFrame < 0.0 ? 0.0 : Math.min(0.1, now - lastFrame);
		lastFrame = now;
		boolean boost = DriveClient.boosting();
		double wanted = CameraControl.isDetached() ? 0.0
				: Mth.clamp((DriveClient.pace() - FROM) / (1.0 - FROM), 0.0, 1.0) * (boost ? 1.0 : 0.6);
		shown += (wanted - shown) * (1.0 - Math.exp(-dt * 8.0));
		if (shown < 0.02) {
			return;
		}
		double cx = canvas.exactWidth() / 2.0;
		double cy = canvas.exactHeight() / 2.0;
		double reach = Math.hypot(cx, cy);
		for (int i = 0; i < LINES; i++) {
			double rate = 2.6 + 2.2 * random(i, 1);
			double turn = now * rate + random(i, 2);
			int life = (int) Math.floor(turn);
			double k = turn - life; // 0 = 안쪽에서 나타남, 1 = 화면 밖으로 지나감
			double angle = Math.PI * 2.0 * (i + random(i + life * 131, 3)) / LINES;
			double length = reach * (0.10 + 0.16 * random(i + life * 131, 4)) * (0.6 + 0.6 * shown);
			double at = reach * (CLEAR + 0.12 * random(i + life * 131, 5) + 0.35 * k) + length / 2.0;
			double alpha = shown * 0.5 * Math.sin(Math.PI * k);
			double x = cx + Math.cos(angle) * at;
			double y = cy + Math.sin(angle) * at;
			int rgb = boost && i % 2 == 0 ? PINK : WHITE;
			canvas.rect(x, y, length, 1.6, angle, argb(rgb, alpha * 0.35));
			canvas.rect(x, y, length * 0.8, 0.7, angle, argb(rgb, alpha));
		}
	}

	private static int argb(int rgb, double alpha) {
		return (int) Math.round(Mth.clamp(alpha, 0.0, 1.0) * 255.0) << 24 | rgb;
	}

	private static double random(int seed, int salt) {
		double v = Math.sin(seed * 127.1 + salt * 311.7) * 43758.5453;
		return v - Math.floor(v);
	}
}

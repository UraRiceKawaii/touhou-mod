package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 게임 필드의 날씨 모양: 황사의 뿌연 먼 곳, 쾌청의 햇살, 오로라. 하늘은 카메라를 둘러싼 큰 반구로 물들인다. */
public final class FieldWeatherShape {
	private static final int AROUND = 32;
	private static final int UPWARD = 14;
	private static final double SKY = 110.0;

	/** 황사 안개 겹: 거리(블록)와 불투명도. 가까운 곳은 싸움에 방해되지 않게 비워 둔다. */
	private static final double[][] HAZE = {{SKY, 0.55}, {70.0, 0.22}, {48.0, 0.14}, {32.0, 0.08}};
	private static final int DUST = 0xD9B36A;
	private static final int DUST_DARK = 0xB88A45;

	private static final int RAYS = 26;
	private static final double RAY_HEIGHT = 46.0;
	private static final Vec3 RAY_LEAN = new Vec3(0.42, 0.0, 0.2);

	/** 오로라 높이: 필드 바닥에서 (블록). 맵 범위의 위쪽 끝은 보이지 않는 벽 때문에 하늘 끝이라 쓰지 않는다. */
	private static final double AURORA_HEIGHT = 44.0;
	private static final int CURTAINS = 4;
	private static final int CURTAIN_STEPS = 72;
	private static final int[] AURORA = {0x4DF0B0, 0x3FD8E8, 0x6EF08A, 0x59E8C8};
	private static final int AURORA_TOP = 0xB45CF0;

	private FieldWeatherShape() {
	}

	/** 하늘을 물들이는 구 한 겹 (카메라가 가운데). 아래쪽 끝은 옅다. */
	private static void dome(FxCanvas canvas, double radius, int horizon, int zenith, float alphaHorizon,
			float alphaZenith) {
		for (int j = 0; j < UPWARD; j++) {
			double e0 = elevation(j);
			double e1 = elevation(j + 1);
			int c0 = domeColor(e0, horizon, zenith, alphaHorizon, alphaZenith);
			int c1 = domeColor(e1, horizon, zenith, alphaHorizon, alphaZenith);
			for (int i = 0; i < AROUND; i++) {
				double a0 = Math.PI * 2.0 * i / AROUND;
				double a1 = Math.PI * 2.0 * ((i + 1) % AROUND) / AROUND;
				canvas.quad(at(radius, a0, e0), at(radius, a1, e0), at(radius, a1, e1), at(radius, a0, e1),
						c0, c0, c1, c1);
			}
		}
	}

	private static double elevation(int j) {
		return -Math.PI / 2.0 + Math.PI * j / UPWARD;
	}

	private static int domeColor(double elevation, int horizon, int zenith, float alphaHorizon, float alphaZenith) {
		float t = (float) Mth.clamp(Math.sin(elevation), 0.0, 1.0);
		return FxCanvas.argb(ARGB.linearLerp(t, horizon | 0xFF000000, zenith | 0xFF000000),
				Mth.lerp(t, alphaHorizon, alphaZenith));
	}

	private static Vec3 at(double radius, double angle, double elevation) {
		double flat = Math.cos(elevation) * radius;
		return new Vec3(Math.cos(angle) * flat, Math.sin(elevation) * radius, Math.sin(angle) * flat);
	}

	/** 황사: 멀수록 모래색으로 뿌옇다. */
	public static void dustHaze(FxCanvas canvas, double seconds, float alpha) {
		float breath = (float) (0.92 + 0.08 * Math.sin(seconds * 0.9));
		for (double[] haze : HAZE) {
			float a = (float) haze[1] * alpha * breath;
			dome(canvas, haze[0], DUST, DUST_DARK, a, a * 0.85f);
		}
	}

	/** 쾌청: 따뜻한 금빛 하늘. */
	public static void sunnySky(FxCanvas canvas, float alpha) {
		dome(canvas, SKY, 0xFFD27A, 0xFFE9A8, 0.34f * alpha, 0.16f * alpha);
	}

	/** 오로라가 잘 보이도록 어두워진 하늘. */
	public static void nightSky(FxCanvas canvas, float alpha) {
		dome(canvas, SKY, 0x1B3A5C, 0x0A1030, 0.5f * alpha, 0.72f * alpha);
	}

	/** 쾌청: 필드 곳곳에 비스듬히 내리는 햇살. 천천히 밝아졌다 어두워진다. */
	public static void sunRays(FxCanvas canvas, double minX, double maxX, double minZ, double maxZ, double floorY,
			Vec3 camera, double seconds, float alpha) {
		for (int i = 0; i < RAYS; i++) {
			Vec3 foot = new Vec3(Mth.lerp(random(i), minX, maxX), floorY, Mth.lerp(random(i + 100), minZ, maxZ))
					.subtract(camera);
			double distance = Math.sqrt(foot.x * foot.x + foot.z * foot.z);
			float near = (float) Mth.clamp((distance - 5.0) / 8.0, 0.0, 1.0); // 바로 앞을 가리지 않게
			float glow = (float) (0.55 + 0.45 * Math.sin(seconds * (0.25 + 0.2 * random(i + 200)) + i * 2.1));
			float a = 0.15f * alpha * near * glow;
			if (a <= 0.004f) {
				continue;
			}
			Vec3 top = foot.add(RAY_LEAN.x * RAY_HEIGHT, RAY_HEIGHT, RAY_LEAN.z * RAY_HEIGHT);
			Vec3 side = top.subtract(foot).cross(foot.add(top).scale(0.5)).normalize()
					.scale(0.7 + 1.1 * random(i + 300));
			int core = FxCanvas.argb(0xFFE9A0, a);
			int clear = FxCanvas.argb(0xFFE9A0, 0.0f);
			// 가운데가 밝고 양옆과 위로 옅어진다
			canvas.quad(foot.subtract(side), foot, top, top.subtract(side), clear, core, clear, clear);
			canvas.quad(foot, foot.add(side), top.add(side), top, core, clear, clear, clear);
		}
	}

	/** 필드 위 하늘에 일렁이는 빛의 커튼. */
	public static void aurora(FxCanvas canvas, double minX, double maxX, double minZ, double maxZ, double floorY,
			Vec3 camera, double seconds, float alpha) {
		for (int k = 0; k < CURTAINS; k++) {
			double z = Mth.lerp((k + 0.5) / CURTAINS, minZ, maxZ);
			double base = floorY + AURORA_HEIGHT + 7.0 * random(k + 400);
			for (int i = 0; i < CURTAIN_STEPS; i++) {
				double t0 = (double) i / CURTAIN_STEPS;
				double t1 = (double) (i + 1) / CURTAIN_STEPS;
				Vec3 a = curtain(t0, k, minX, maxX, z, base, seconds).subtract(camera);
				Vec3 b = curtain(t1, k, minX, maxX, z, base, seconds).subtract(camera);
				float fa = brightness(t0, k, seconds) * alpha;
				float fb = brightness(t1, k, seconds) * alpha;
				double h = 20.0 + 6.0 * random(k + 500);
				Vec3 low = new Vec3(0.0, h * 0.22, 0.0);
				Vec3 high = new Vec3(0.0, h, 0.0);
				int rgb = AURORA[k % AURORA.length];
				// 아래 끝은 짧게, 위로는 길게 옅어지며 보라색이 된다
				canvas.quad(a, b, b.add(low), a.add(low), FxCanvas.argb(rgb, 0.0f), FxCanvas.argb(rgb, 0.0f),
						FxCanvas.argb(rgb, 0.75f * fb), FxCanvas.argb(rgb, 0.75f * fa));
				canvas.quad(a.add(low), b.add(low), b.add(high), a.add(high), FxCanvas.argb(rgb, 0.75f * fa),
						FxCanvas.argb(rgb, 0.75f * fb), FxCanvas.argb(AURORA_TOP, 0.0f),
						FxCanvas.argb(AURORA_TOP, 0.0f));
			}
		}
	}

	private static Vec3 curtain(double t, int k, double minX, double maxX, double z, double base, double seconds) {
		double wave = Math.sin(t * 9.0 + seconds * 0.35 + k * 1.7) * 6.0 + Math.sin(t * 21.0 - seconds * 0.55 + k) * 2.2;
		return new Vec3(Mth.lerp(t, minX, maxX), base + Math.sin(t * 6.0 + seconds * 0.3 + k) * 2.0, z + wave);
	}

	private static float brightness(double t, int k, double seconds) {
		double ends = Math.min(1.0, Math.min(t, 1.0 - t) * 6.0);
		double shimmer = 0.65 + 0.2 * Math.sin(t * 40.0 + seconds * 1.3 + k * 2.0) + 0.15 * Math.sin(t * 90.0 - seconds * 2.1);
		return (float) (ends * shimmer);
	}

	private static double random(int index) {
		double v = Math.sin(index * 78.233 + 4.1) * 43758.5453;
		return v - Math.floor(v);
	}
}

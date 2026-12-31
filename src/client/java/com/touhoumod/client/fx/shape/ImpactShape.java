package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import net.minecraft.world.phys.Vec3;

/**
 * 땅에 내리꽂힌 에너지가 터지는 모습의 조각들 ({@link com.touhoumod.client.render.FxLayer#GLOW}로 그릴 것):
 * 부풀어 오르는 반구, 땅을 따라 뻗는 빛살, 튀어 오르는 불똥, 땅에서 피어오르는 빛. 무작위 배치는 seed로 정해져 프레임마다 같다.
 */
public final class ImpactShape {
	private static final int AROUND = 40;
	private static final int UPWARD = 9;
	/** 카메라에 이보다 가까운 불똥은 화면을 가리므로 그리지 않는다 (블록). */
	private static final double NEAR = 1.8;

	private ImpactShape() {
	}

	/** 0~1의 정해진 무작위 값. */
	private static double random(int seed, int index) {
		double v = Math.sin(seed * 12.9898 + index * 78.233) * 43758.5453;
		return v - Math.floor(v);
	}

	/** 반구 껍질. 땅 쪽이 진하고 꼭대기로 갈수록 옅다. */
	public static void dome(FxCanvas canvas, Vec3 center, double radius, int low, int high, float alpha) {
		for (int j = 0; j < UPWARD; j++) {
			double e0 = Math.PI / 2.0 * j / UPWARD;
			double e1 = Math.PI / 2.0 * (j + 1) / UPWARD;
			int c0 = domeColor(low, high, alpha, (double) j / UPWARD);
			int c1 = domeColor(low, high, alpha, (double) (j + 1) / UPWARD);
			for (int i = 0; i < AROUND; i++) {
				double a0 = Math.PI * 2.0 * i / AROUND;
				double a1 = Math.PI * 2.0 * (i + 1) / AROUND;
				canvas.quad(sphere(center, radius, a0, e0), sphere(center, radius, a1, e0), sphere(center, radius, a1, e1),
						sphere(center, radius, a0, e1), c0, c0, c1, c1);
			}
		}
	}

	private static int domeColor(int low, int high, float alpha, double k) {
		return FxCanvas.argb(k < 0.35 ? low : high, alpha * (float) Math.pow(1.0 - k, 1.6));
	}

	private static Vec3 sphere(Vec3 center, double radius, double angle, double elevation) {
		double flat = Math.cos(elevation) * radius;
		return center.add(Math.cos(angle) * flat, Math.sin(elevation) * radius, Math.sin(angle) * flat);
	}

	/** 가운데에서 땅을 따라 뾰족하게 뻗는 빛살. reach = 가장 긴 빛살 끝까지의 거리. */
	public static void rays(FxCanvas canvas, Vec3 center, double inner, double reach, int count, int seed, int color,
			float alpha) {
		int near = FxCanvas.argb(color, alpha);
		int far = FxCanvas.argb(color, 0f);
		for (int i = 0; i < count; i++) {
			double angle = Math.PI * 2.0 * (i + 0.7 * random(seed, i)) / count;
			double end = inner + (reach - inner) * (0.55 + 0.45 * random(seed, i + 100));
			double half = 0.10 + 0.14 * random(seed, i + 200);
			Vec3 along = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
			Vec3 side = new Vec3(-along.z, 0.0, along.x).scale(half);
			Vec3 from = center.add(along.scale(inner));
			Vec3 to = center.add(along.scale(end));
			canvas.quad(from.subtract(side), from.add(side), to, to, near, near, far, far);
		}
	}

	/** 사방으로 튀어 올랐다 떨어지는 불똥. seconds = 터진 뒤 지난 시간. */
	public static void sparks(FxCanvas canvas, Vec3 center, double speed, int count, int seed, double seconds, int color,
			int accent, float alpha) {
		for (int i = 0; i < count; i++) {
			double angle = Math.PI * 2.0 * random(seed, i + 300);
			double out = speed * (0.35 + 0.65 * random(seed, i + 400));
			double up = speed * (0.5 + 0.9 * random(seed, i + 500));
			Vec3 head = spark(center, angle, out, up, seconds);
			Vec3 tail = spark(center, angle, out, up, Math.max(0.0, seconds - 0.07));
			if (head.y > center.y && head.lengthSqr() > NEAR * NEAR) {
				EnergyBoltShape.streak(canvas, tail, head, 0.045, FxCanvas.argb(i % 4 == 0 ? accent : color, alpha));
			}
		}
	}

	private static Vec3 spark(Vec3 center, double angle, double out, double up, double t) {
		return center.add(Math.cos(angle) * out * t, up * t - 11.0 * t * t, Math.sin(angle) * out * t);
	}

	/** 범위 안의 땅에서 계속 피어오르는 가는 빛. */
	public static void motes(FxCanvas canvas, Vec3 center, double radius, int count, int seed, double seconds,
			int color, int accent, float alpha) {
		for (int i = 0; i < count; i++) {
			double k = seconds * (0.9 + 0.7 * random(seed, i + 600)) + random(seed, i + 700);
			k -= Math.floor(k);
			double angle = Math.PI * 2.0 * random(seed, i + 800);
			double r = radius * Math.sqrt(random(seed, i + 900));
			Vec3 at = center.add(Math.cos(angle) * r, k * 3.2, Math.sin(angle) * r);
			EnergyBoltShape.streak(canvas, at, at.add(0.0, 0.55, 0.0), 0.03,
					FxCanvas.argb(i % 4 == 0 ? accent : color, alpha * (float) Math.sin(Math.PI * k)));
		}
	}

	/** 하늘의 한 점으로 빨려 드는 빛줄기. */
	public static void gather(FxCanvas canvas, Vec3 center, double radius, int count, int seed, double seconds, int color,
			int accent, float alpha) {
		for (int i = 0; i < count; i++) {
			double k = seconds * (1.4 + random(seed, i + 1000)) + random(seed, i + 1100);
			k -= Math.floor(k);
			Vec3 way = sphere(Vec3.ZERO, 1.0, Math.PI * 2.0 * random(seed, i + 1200), Math.PI * (random(seed, i + 1300) - 0.5));
			double far = radius * (1.0 - k);
			EnergyBoltShape.streak(canvas, center.add(way.scale(far + 0.5 + far * 0.25)), center.add(way.scale(far)), 0.05,
					FxCanvas.argb(i % 4 == 0 ? accent : color, alpha * (float) k));
		}
	}
}

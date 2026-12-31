package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import net.minecraft.world.phys.Vec3;

/**
 * 땅을 뚫고 바위가 솟을 때 (텐시 "요석"): 땅에 퍼지는 금, 밀려 올라온 돌조각, 튀어 오르는 파편, 흙먼지와 빛.
 * 자리와 크기는 seed로 정해져 프레임마다 같다. 좌표는 카메라 기준.
 */
public final class RubbleShape {
	private static final int SLABS = 10;
	private static final int DEBRIS = 26;
	private static final int CRACKS = 11;
	private static final int RAYS = 14;
	private static final int WAVE = 40;
	private static final double GRAVITY = 16.0;
	/** 돌덩이 한 면을 나누는 칸 수. */
	private static final int CELLS = 3;
	private static final int[] ROCK = {0x5A6070, 0x7C8494, 0x9CA3B1};
	private static final int[] EARTH = {0x5A6070, 0x7C8494, 0x4E3722, 0x5C422A};

	private RubbleShape() {
	}

	/**
	 * 돌조각과 파편 ({@link com.touhoumod.client.render.FxLayer#OPAQUE}).
	 *
	 * @param seconds 솟기 시작한 뒤 지난 시간
	 * @param stay    밀려 올라온 돌조각이 남은 정도 (1 = 그대로, 0 = 사라짐)
	 */
	public static void rocks(FxCanvas canvas, Vec3 base, double radius, double seconds, double stay, float light, int seed) {
		double pop = Math.min(1.0, seconds / 0.12);
		double lift = pop * (1.0 + 0.45 * Math.sin(Math.PI * pop)) * stay; // 살짝 튀어 올랐다가 자리 잡는다
		for (int i = 0; i < SLABS; i++) {
			double angle = Math.PI * 2.0 * (i + 0.6 * random(seed, i)) / SLABS;
			Vec3 out = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
			double size = 0.06 + 0.07 * random(seed, i + 20);
			Vec3 center = base.add(out.scale(radius * (1.1 + 0.3 * random(seed, i + 40)))).add(0.0, size * (1.5 * lift - 1.1), 0.0);
			Vec3 axis = new Vec3(out.z, 0.0, -out.x);
			chunk(canvas, center, size, 1.5, axis, 0.5 + 0.5 * random(seed, i + 60), seed + i, EARTH, light);
		}
		for (int i = 0; i < DEBRIS; i++) {
			double angle = Math.PI * 2.0 * random(seed, i + 100);
			double speed = 1.2 + 2.6 * random(seed, i + 130);
			double up = 3.0 + 4.5 * random(seed, i + 160);
			double y = up * seconds - GRAVITY * seconds * seconds / 2.0;
			if (y < -0.1) {
				continue; // 땅에 떨어졌다
			}
			Vec3 out = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
			Vec3 axis = new Vec3(random(seed, i + 190) - 0.5, random(seed, i + 220) - 0.5, random(seed, i + 250) - 0.5).normalize();
			chunk(canvas, base.add(out.scale(radius * 0.8 + speed * seconds)).add(0.0, y, 0.0), 0.035 + 0.07 * random(seed, i + 280),
					1.0, axis, seconds * (6.0 + 10.0 * random(seed, i + 310)), seed + i + 50, EARTH, light);
		}
	}

	/** 땅의 금, 퍼지는 흙먼지 고리, 틈에서 새어 나오는 빛 ({@link com.touhoumod.client.render.FxLayer#GLOW}). */
	public static void glow(FxCanvas canvas, Vec3 base, double radius, double seconds, double stay, int seed) {
		Vec3 ground = base.add(0.0, 0.03, 0.0);
		double grow = Math.min(1.0, 0.35 + seconds / 0.15);
		float hot = (float) Math.max(0.0, 1.0 - seconds / 0.45);
		for (int i = 0; i < CRACKS; i++) {
			double angle = Math.PI * 2.0 * (i + 0.7 * random(seed, i + 400)) / CRACKS;
			double length = (0.7 + 0.9 * random(seed, i + 420)) * grow;
			Vec3 at = ground.add(Math.cos(angle) * radius * 0.85, 0.0, Math.sin(angle) * radius * 0.85);
			for (int k = 0; k < 4; k++) {
				double turn = angle + (random(seed, i * 7 + k + 440) - 0.5) * 1.1;
				Vec3 way = new Vec3(Math.cos(turn), 0.0, Math.sin(turn));
				Vec3 next = at.add(way.scale(length / 4.0));
				Vec3 side = new Vec3(-way.z, 0.0, way.x);
				double w0 = 0.05 * (1.0 - k / 4.0);
				double w1 = 0.05 * (1.0 - (k + 1) / 4.0);
				canvas.quad(at.add(side.scale(w0)), next.add(side.scale(w1)), next.subtract(side.scale(w1)),
						at.subtract(side.scale(w0)), FxCanvas.argb(0x1C140E, (float) (0.85 * stay)));
				if (hot > 0f) {
					canvas.quad(at.add(side.scale(w0 * 2.2)), next.add(side.scale(w1 * 2.2)), next.subtract(side.scale(w1 * 2.2)),
							at.subtract(side.scale(w0 * 2.2)), FxCanvas.argb(0xFFD98A, hot * 0.8f));
				}
				at = next;
			}
		}
		double wave = seconds / 0.4;
		if (wave < 1.0) {
			double eased = 1.0 - (1.0 - wave) * (1.0 - wave);
			double outer = radius * (0.9 + 2.0 * eased);
			float alpha = (float) (0.65 * (1.0 - wave));
			for (int i = 0; i < WAVE; i++) {
				double a0 = Math.PI * 2.0 * i / WAVE;
				double a1 = Math.PI * 2.0 * (i + 1) / WAVE;
				double h0 = (0.18 + 0.22 * random(seed, i + 500)) * (1.0 - 0.5 * wave);
				double h1 = (0.18 + 0.22 * random(seed, (i + 1) % WAVE + 500)) * (1.0 - 0.5 * wave);
				Vec3 p0 = ground.add(Math.cos(a0) * outer, 0.0, Math.sin(a0) * outer);
				Vec3 p1 = ground.add(Math.cos(a1) * outer, 0.0, Math.sin(a1) * outer);
				canvas.quad(p0, p1, p1.add(0.0, h1, 0.0), p0.add(0.0, h0, 0.0), FxCanvas.argb(0xCDB48C, alpha),
						FxCanvas.argb(0xCDB48C, alpha), FxCanvas.argb(0xCDB48C, 0f), FxCanvas.argb(0xCDB48C, 0f));
				Vec3 in0 = ground.add(Math.cos(a0) * outer * 0.6, 0.0, Math.sin(a0) * outer * 0.6);
				Vec3 in1 = ground.add(Math.cos(a1) * outer * 0.6, 0.0, Math.sin(a1) * outer * 0.6);
				canvas.quad(in0, in1, p1, p0, FxCanvas.argb(0xCDB48C, 0f), FxCanvas.argb(0xCDB48C, 0f),
						FxCanvas.argb(0xCDB48C, alpha * 0.8f), FxCanvas.argb(0xCDB48C, alpha * 0.8f));
			}
		}
		if (hot > 0f) {
			for (int i = 0; i < RAYS; i++) {
				double angle = Math.PI * 2.0 * (i + random(seed, i + 600)) / RAYS;
				double r = radius * (1.0 + 0.12 * random(seed, i + 620));
				double from = seconds * (3.0 + 4.0 * random(seed, i + 640));
				double length = (0.5 + 0.9 * random(seed, i + 660)) * hot;
				Vec3 at = ground.add(Math.cos(angle) * r, from, Math.sin(angle) * r);
				Vec3 side = new Vec3(-at.z, 0.0, at.x).normalize().scale(0.022); // 카메라를 향한 폭. 위로 갈수록 옅어진다
				Vec3 tip = at.add(0.0, length, 0.0);
				int bright = FxCanvas.argb(0xFFF2CC, hot * 0.9f);
				int clear = FxCanvas.argb(0xFFC868, 0f);
				canvas.quad(at.subtract(side), at.add(side), tip.add(side.scale(0.2)), tip.subtract(side.scale(0.2)), bright, bright,
						clear, clear);
			}
		}
	}

	/** 모서리가 들쭉날쭉한 돌덩이 하나. size = 반폭, tall = 높이 비율, axis 둘레로 angle만큼 돌아가 있다. */
	static void chunk(FxCanvas canvas, Vec3 center, double size, double tall, Vec3 axis, double angle, int seed, float light) {
		chunk(canvas, center, size, tall, axis, angle, seed, ROCK, light);
	}

	private static void chunk(FxCanvas canvas, Vec3 center, double size, double tall, Vec3 axis, double angle, int seed,
			int[] colors, float light) {
		Vec3[] corner = new Vec3[8];
		for (int i = 0; i < 8; i++) {
			Vec3 p = new Vec3((i & 1) == 0 ? -1 : 1, (i & 2) == 0 ? -tall : tall, (i & 4) == 0 ? -1 : 1);
			corner[i] = center.add(turn(p.scale(size * (0.65 + 0.45 * random(seed, i + 700))), axis, angle));
		}
		int color = colors[(int) (random(seed, 720) * colors.length)];
		face(canvas, center, corner, 0, 1, 3, 2, color, light);
		face(canvas, center, corner, 4, 5, 7, 6, color, light);
		face(canvas, center, corner, 0, 1, 5, 4, color, light);
		face(canvas, center, corner, 2, 3, 7, 6, color, light);
		face(canvas, center, corner, 0, 2, 6, 4, color, light);
		face(canvas, center, corner, 1, 3, 7, 5, color, light);
	}

	private static void face(FxCanvas canvas, Vec3 center, Vec3[] p, int a, int b, int c, int d, int color, float light) {
		Vec3 out = p[a].add(p[b]).add(p[c]).add(p[d]).scale(0.25).subtract(center).normalize();
		float lit = light * (float) (0.8 + 0.3 * out.dot(KeystoneShape.SUN));
		for (int i = 0; i < CELLS; i++) { // 블록 텍스처처럼 얼룩진 칸
			for (int j = 0; j < CELLS; j++) {
				double u0 = (double) i / CELLS;
				double u1 = (i + 1.0) / CELLS;
				double v0 = (double) j / CELLS;
				double v1 = (j + 1.0) / CELLS;
				float grain = (float) (0.82 + 0.36 * random(color & 255, a * 31 + c * 17 + i * 5 + j));
				canvas.quad(across(p, a, b, c, d, u0, v0), across(p, a, b, c, d, u1, v0), across(p, a, b, c, d, u1, v1),
						across(p, a, b, c, d, u0, v1), KeystoneShape.shade(color, lit * grain));
			}
		}
	}

	private static Vec3 across(Vec3[] p, int a, int b, int c, int d, double u, double v) {
		return p[a].lerp(p[b], u).lerp(p[d].lerp(p[c], u), v);
	}

	/** p를 axis(단위 벡터) 둘레로 angle만큼 돌린다. */
	static Vec3 turn(Vec3 p, Vec3 axis, double angle) {
		double cos = Math.cos(angle);
		return p.scale(cos).add(axis.cross(p).scale(Math.sin(angle))).add(axis.scale(axis.dot(p) * (1.0 - cos)));
	}

	static double random(int seed, int index) {
		double v = Math.sin((seed % 997) * 37.719 + index * 78.233 + 4.1) * 43758.5453;
		return v - Math.floor(v);
	}
}

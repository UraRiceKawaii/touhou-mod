package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import net.minecraft.world.phys.Vec3;

/**
 * 르무엔 조준경({@code textures/gui/scope_reticle.png})과 같은 모양을 바닥에 눕혀 그린다
 * ({@link com.touhoumod.client.render.FxLayer#GLOW}로 그릴 것). 숫자는 그림의 픽셀(256픽셀 기준, 가운데가 0, y가 아래)이고
 * 바깥 분홍 원이 반경에 맞는다. 선은 바닥에서도 잘 보이게 그림보다 굵다.
 */
public final class ReticleShape {
	private static final int PINK = 0xFF8AC8;
	private static final int HOT = 0xFF3F9E;
	private static final int WHITE = 0xFFFFFF;
	/** 그림에서 바깥 분홍 원의 반지름. */
	private static final double CIRCLE = 107.0;
	private static final double THICKER = 1.9;
	private static final int ARC_SEGMENTS = 20;
	/** 수정 조각 (안쪽 끝, 넓은 곳, 바깥 끝, 넓은 곳). 나머지 둘은 반 바퀴 돌린 모양이다. */
	private static final double[][] CRYSTALS = {
			{47.5, -32.2, 59.5, -44.0, 72.8, -48.7, 57.5, -33.5}, {54.0, -19.8, 72.0, -29.8, 89.7, -31.8, 67.5, -19.2},
			{-47.5, -32.3, -52.5, -41.0, -72.5, -50.0, -63.0, -38.5}, {-54.0, -19.8, -62.5, -28.0, -89.7, -33.5, -75.0, -23.5}};

	private final FxCanvas canvas;
	private final Vec3 center;
	private final double scale;
	private final double cos;
	private final double sin;
	private final float alpha;

	private ReticleShape(FxCanvas canvas, Vec3 center, double radius, double turn, float alpha) {
		this.canvas = canvas;
		this.center = center;
		this.scale = radius / CIRCLE;
		this.cos = Math.cos(turn);
		this.sin = Math.sin(turn);
		this.alpha = alpha;
	}

	/**
	 * @param center 가운데 (카메라 기준 좌표, 바닥 높이)
	 * @param radius 바깥 분홍 원의 반경 (블록)
	 * @param turn   도는 각도 (라디안)
	 * @param spread 네 방향의 하얀 가시와 수정 조각이 바깥으로 물러난 정도 (0 = 그림 그대로, 1 = 반경의 절반만큼)
	 */
	public static void draw(FxCanvas canvas, Vec3 center, double radius, double turn, double spread, float alpha) {
		if (radius > 0.0 && alpha > 0f) {
			new ReticleShape(canvas, center, radius, turn, alpha).draw(spread * CIRCLE * 0.5);
		}
	}

	private void draw(double out) {
		for (int q = 0; q < 4; q++) {
			double c = q == 0 ? 1 : q == 2 ? -1 : 0;
			double s = q == 1 ? 1 : q == 3 ? -1 : 0;
			double start = Math.PI / 2.0 * q;
			arc(CIRCLE, start, 14.3, 75.7, 9.0, PINK, 0.35f); // 둘레로 번지는 빛
			arc(CIRCLE, start, 14.3, 75.7, 2.1 * THICKER, PINK, 1f);
			arc(99.7, start, 30.5, 59.5, 1.25 * THICKER, WHITE, 1f);
			spoke(c, s, 15.0, 59.0, 0.75 * THICKER);
			spoke(c, s, 26.7, 28.3, 3.8);
			spoke(c, s, 39.0, 41.0, 6.0);
			spoke(c, s, 51.7, 53.3, 3.8);
			spike(c, s, out, 8.5, PINK, 0.4f);
			spike(c, s, out, 5.0, WHITE, 1f);
		}
		for (double[] p : CRYSTALS) {
			double length = Math.hypot(p[0] + p[4], p[1] + p[5]);
			double dx = (p[0] + p[4]) / length * out;
			double dy = (p[1] + p[5]) / length * out;
			for (int sign = -1; sign <= 1; sign += 2) {
				crystal(p, dx, dy, sign);
			}
		}
		dot(7.5, HOT);
		dot(3.6, WHITE);
	}

	/** 그림의 점을 바닥 위의 점으로. */
	private Vec3 at(double x, double y) {
		return center.add((x * cos - y * sin) * scale, 0.0, (x * sin + y * cos) * scale);
	}

	private void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, float strength) {
		canvas.quad(a, b, c, d, FxCanvas.argb(color, alpha * strength));
	}

	private void arc(double radius, double start, double from, double to, double width, int color, float strength) {
		double in = radius - width / 2.0;
		double far = radius + width / 2.0;
		for (int i = 0; i < ARC_SEGMENTS; i++) {
			double a = start + Math.toRadians(from + (to - from) * i / ARC_SEGMENTS);
			double b = start + Math.toRadians(from + (to - from) * (i + 1) / ARC_SEGMENTS);
			quad(at(Math.cos(a) * in, Math.sin(a) * in), at(Math.cos(a) * far, Math.sin(a) * far),
					at(Math.cos(b) * far, Math.sin(b) * far), at(Math.cos(b) * in, Math.sin(b) * in), color, strength);
		}
	}

	/** (c, s) 방향으로 from에서 to까지의 막대 (half = 반폭). */
	private void spoke(double c, double s, double from, double to, double half) {
		quad(along(c, s, from, -half), along(c, s, to, -half), along(c, s, to, half), along(c, s, from, half), PINK, 1f);
	}

	private void spike(double c, double s, double out, double half, int color, float strength) {
		quad(along(c, s, 64.0 + out, 0.0), along(c, s, 101.0 + out, -half), along(c, s, 112.2 + out, 0.0),
				along(c, s, 101.0 + out, half), color, strength);
	}

	private Vec3 along(double c, double s, double far, double side) {
		return at(c * far - s * side, s * far + c * side);
	}

	private void crystal(double[] p, double dx, double dy, int sign) {
		Vec3 inner = at((p[0] + dx) * sign, (p[1] + dy) * sign);
		Vec3 outer = at((p[4] + dx) * sign, (p[5] + dy) * sign);
		quad(inner, at((p[2] + dx) * sign, (p[3] + dy) * sign), outer, at((p[6] + dx) * sign, (p[7] + dy) * sign), WHITE,
				0.87f);
		Vec3 middle = inner.add(outer).scale(0.5);
		Vec3 along = outer.subtract(inner).normalize();
		Vec3 side = new Vec3(-along.z, 0.0, along.x).scale(0.75 * THICKER * scale);
		quad(inner, middle.add(side), outer, middle.subtract(side), PINK, 1f);
	}

	/** 가운데의 마름모 점. */
	private void dot(double size, int color) {
		quad(at(size, 0.0), at(0.0, size), at(-size, 0.0), at(0.0, -size), color, 1f);
	}
}

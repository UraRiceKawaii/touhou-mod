package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import net.minecraft.world.phys.Vec3;

/**
 * 르무엔 조준경 모양 ({@link com.touhoumod.client.render.FxLayer#GLOW}로 그릴 것): 끝이 가늘게 빠지는 분홍 호, 네 방향의 하얀 칼날,
 * 양쪽 면의 밝기가 다른 수정 조각. 궁극기의 바닥과 하늘에 수평으로 눕혀 그린다. 조준경 그림
 * ({@code textures/gui/scope_reticle.png})도 이 모양을 그대로 그린 것이라, 모양을 바꾸면 그림도 다시 만들어야 한다.
 *
 * <p>숫자는 그림 크기를 256으로 봤을 때의 길이(가운데가 0)이고, 바깥 분홍 호가 반경에 맞는다.
 */
public final class ReticleShape {
	private static final int PINK = 0xFF84C6;
	private static final int HOT = 0xFF3D9C;
	private static final int PALE = 0xFFC6E5;
	private static final int WHITE = 0xFFFFFF;
	/** 바깥 분홍 호의 반지름. */
	public static final double CIRCLE = 107.0;
	private static final int ARC_SEGMENTS = 28;
	private static final int BLADE_SEGMENTS = 12;
	/** 좌우 칼날의 위아래에 놓인 수정 조각: 축에서 벌어진 각도(도), 안쪽 끝, 바깥 끝, 반폭. */
	private static final double[][] CRYSTALS = {{18.0, 56.0, 96.0, 3.9}, {32.0, 57.0, 88.0, 3.2}};
	private static final double[][] NO_CRYSTALS = {};

	/** 굵기: 선 굵기 배율, glow = 둘레로 번지는 빛의 세기. */
	public record Style(double thickness, float glow) {
	}

	private final FxCanvas canvas;
	private final Vec3 center;
	private final double scale;
	private final double turn;
	private final double out;
	private final Style style;
	private final float alpha;

	private ReticleShape(FxCanvas canvas, Vec3 center, double radius, double turn, double spread, Style style,
			float alpha) {
		this.canvas = canvas;
		this.center = center;
		this.scale = radius / CIRCLE;
		this.turn = turn;
		this.out = spread * CIRCLE * 0.5;
		this.style = style;
		this.alpha = alpha;
	}

	/**
	 * @param center 가운데 (카메라 기준 좌표)
	 * @param radius 바깥 분홍 호의 반경 (블록)
	 * @param turn   도는 각도 (라디안)
	 * @param spread 칼날과 수정 조각이 바깥으로 물러난 정도 (0 = 다 모임, 1 = 반경의 절반만큼)
	 */
	public static void draw(FxCanvas canvas, Vec3 center, double radius, double turn, double spread, Style style,
			float alpha) {
		if (radius > 0.0 && alpha > 0f) {
			new ReticleShape(canvas, center, radius, turn, spread, style, alpha).draw();
		}
	}

	private void draw() {
		for (int q = 0; q < 4; q++) {
			double axis = Math.PI / 2.0 * q;
			glowArc(CIRCLE, axis, 11.0, 79.0, 7.0);
			arc(CIRCLE, axis, 11.0, 79.0, 2.1, PINK, 1f);
			arc(111.2, axis, 25.0, 65.0, 0.7, PALE, 0.85f);
			arc(99.5, axis, 29.0, 61.0, 1.15, WHITE, 1f);
			for (int i = -3; i <= 3; i++) { // 호 안쪽의 가는 눈금
				blade(axis + Math.toRadians(45.0 + 3.6 * i), i == 0 ? 87.5 : 92.0, 97.0, 0.8, i == 0 ? 0.55 : 0.35, 1.0, 1.0,
						WHITE, PALE, 0.9f);
			}

			glowBlade(axis, 62.0 + out, 114.5 + out, 0.72, 8.0);
			blade(axis, 62.0 + out, 114.5 + out, 0.72, 3.7, 2.0, 1.5, WHITE, PALE, 1f);
			for (int side = -1; side <= 1; side += 2) { // 칼날 곁의 작은 깃
				double lean = axis + side * Math.toRadians(4.6);
				blade(lean, 92.0 + out * 1.3, 108.0 + out * 1.3, 0.62, 0.85, 1.6, 1.3, PINK, PINK, 1f);
				for (double[] c : q % 2 == 0 ? CRYSTALS : NO_CRYSTALS) {
					double angle = axis + side * Math.toRadians(c[0]);
					glowBlade(angle, c[1] + out, c[2] + out, 0.42, c[3] * 2.1);
					blade(angle, c[1] + out, c[2] + out, 0.42, c[3], 1.5, 1.8, side < 0 ? WHITE : PALE,
							side < 0 ? PALE : WHITE, 0.95f);
					blade(angle, c[1] + out + 2.0, c[2] + out - 2.0, 0.42, 0.38, 1.0, 1.0, HOT, HOT, 0.8f);
				}
			}

			blade(axis, 11.0, 60.0, 0.7, 0.8, 0.6, 0.8, PINK, PINK, 1f);
			tick(axis, 27.0, 3.4);
			tick(axis, 39.0, 5.8);
			tick(axis, 51.0, 3.4);
			arc(7.6, axis, 22.0, 68.0, 0.75, PINK, 0.95f);
			blade(axis, 0.0, 5.6, 0.0, 1.35, 1.0, 2.6, HOT, HOT, 1f); // 가운데의 네 갈래 별
			blade(axis, 0.0, 2.8, 0.0, 0.85, 1.0, 2.2, WHITE, WHITE, 1f);
		}
		dot(1.15);
	}

	/** 각도와 거리, 옆으로 비낀 길이로 정한 점. */
	private Vec3 at(double angle, double far, double side) {
		double c = Math.cos(angle + turn);
		double s = Math.sin(angle + turn);
		return center.add((c * far - s * side) * scale, 0.0, (s * far + c * side) * scale);
	}

	private int color(int rgb, double strength) {
		return FxCanvas.argb(rgb, alpha * (float) strength);
	}

	/** 양 끝으로 갈수록 가늘어지는 호. */
	private void arc(double radius, double axis, double from, double to, double width, int rgb, float strength) {
		int argb = color(rgb, strength);
		for (int i = 0; i < ARC_SEGMENTS; i++) {
			double t0 = (double) i / ARC_SEGMENTS;
			double t1 = (double) (i + 1) / ARC_SEGMENTS;
			double a = axis + Math.toRadians(from + (to - from) * t0);
			double b = axis + Math.toRadians(from + (to - from) * t1);
			double w0 = width * style.thickness() * 0.5 * taper(t0);
			double w1 = width * style.thickness() * 0.5 * taper(t1);
			canvas.quad(at(a, radius - w0, 0.0), at(a, radius + w0, 0.0), at(b, radius + w1, 0.0), at(b, radius - w1, 0.0),
					argb);
		}
	}

	private static double taper(double t) {
		return Math.pow(Math.max(0.0, Math.sin(Math.PI * t)), 0.55);
	}

	/** 호 둘레로 번지는 빛: 안팎으로 갈수록, 양 끝으로 갈수록 투명해진다. */
	private void glowArc(double radius, double axis, double from, double to, double reach) {
		if (style.glow() <= 0f) {
			return;
		}
		int clear = color(PINK, 0.0);
		for (int i = 0; i < ARC_SEGMENTS; i += 2) {
			double t0 = (double) i / ARC_SEGMENTS;
			double t1 = (double) (i + 2) / ARC_SEGMENTS;
			double a = axis + Math.toRadians(from + (to - from) * t0);
			double b = axis + Math.toRadians(from + (to - from) * t1);
			int c0 = color(PINK, style.glow() * taper(t0));
			int c1 = color(PINK, style.glow() * taper(t1));
			for (int sign = -1; sign <= 1; sign += 2) {
				canvas.quad(at(a, radius, 0.0), at(a, radius + sign * reach, 0.0), at(b, radius + sign * reach, 0.0),
						at(b, radius, 0.0), c0, clear, clear, c1);
			}
		}
	}

	/**
	 * 양 끝이 바늘처럼 빠지는 칼날. 가운데 줄을 경계로 두 면의 색이 다르다.
	 *
	 * @param wide  가장 넓은 곳 (길이 비율)
	 * @param half  가장 넓은 곳의 반폭
	 * @param inner 안쪽 끝으로 좁아지는 모양, outer 바깥 끝 (클수록 오목하고 날카롭게)
	 */
	private void blade(double angle, double from, double to, double wide, double half, double inner, double outer,
			int left, int right, float strength) {
		int l = color(left, strength);
		int r = color(right, strength);
		double size = half * (half < 1.0 ? style.thickness() : 1.0 + (style.thickness() - 1.0) * 0.35);
		for (int part = 0; part < 2; part++) {
			double start = part == 0 ? 0.0 : wide;
			double end = part == 0 ? wide : 1.0;
			for (int i = 0; i < BLADE_SEGMENTS; i++) {
				double k0 = (double) i / BLADE_SEGMENTS;
				double k1 = (double) (i + 1) / BLADE_SEGMENTS;
				double w0 = size * (part == 0 ? swell(k0, inner) : swell(1.0 - k0, outer));
				double w1 = size * (part == 0 ? swell(k1, inner) : swell(1.0 - k1, outer));
				double f0 = from + (to - from) * (start + (end - start) * k0);
				double f1 = from + (to - from) * (start + (end - start) * k1);
				canvas.quad(at(angle, f0, 0.0), at(angle, f0, -w0), at(angle, f1, -w1), at(angle, f1, 0.0), l);
				canvas.quad(at(angle, f0, 0.0), at(angle, f0, w0), at(angle, f1, w1), at(angle, f1, 0.0), r);
			}
		}
	}

	/** 끝(0)에서 가장 넓은 곳(1)까지의 폭: 끝은 바늘처럼 가늘고 배는 꺾이지 않고 둥글게 이어진다. */
	private static double swell(double k, double power) {
		return Math.pow(Math.max(0.0, Math.sin(Math.PI / 2.0 * k)), power);
	}

	/** 칼날 둘레로 번지는 빛. */
	private void glowBlade(double angle, double from, double to, double wide, double reach) {
		if (style.glow() <= 0f) {
			return;
		}
		int mid = color(PINK, style.glow() * 1.3);
		int clear = color(PINK, 0.0);
		double far = from + (to - from) * wide;
		for (int sign = -1; sign <= 1; sign += 2) {
			Vec3 edge = at(angle, far, sign * reach);
			canvas.quad(at(angle, from - 2.0, 0.0), edge, edge, at(angle, far, 0.0), clear, clear, clear, mid);
			canvas.quad(at(angle, far, 0.0), edge, edge, at(angle, to + 3.0, 0.0), mid, clear, clear, clear);
		}
	}

	/** 십자선을 가로지르는 눈금: 양 끝이 가늘다. */
	private void tick(double axis, double far, double half) {
		double w = 0.5 * style.thickness();
		int argb = color(PINK, 1.0);
		canvas.quad(at(axis, far, -half), at(axis, far - w, 0.0), at(axis, far, half), at(axis, far + w, 0.0), argb);
	}

	private void dot(double size) {
		canvas.quad(at(0.0, size, 0.0), at(0.0, 0.0, size), at(0.0, -size, 0.0), at(0.0, 0.0, -size), color(WHITE, 1.0));
	}
}

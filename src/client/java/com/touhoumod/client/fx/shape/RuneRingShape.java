package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.skill.fx.FxShapes;
import com.touhoumod.skill.fx.RuneRings;
import net.minecraft.world.phys.Vec3;

/**
 * 빔을 감싸는 룬 고리 하나를 그린다 ({@link com.touhoumod.client.render.FxLayer#GLOW}로 그릴 것).
 * 고리는 빔 축을 중심으로 하는 짧은 원통 띠다: 반투명한 바탕, 양쪽 테두리 선, 그 사이 사다리 모양 룬 무늬.
 */
public final class RuneRingShape {
	/** 고리 둘레를 나누는 조각 수. */
	private static final int SEGMENTS = 64;
	/**
	 * 룬 무늬 모양들 (띠 폭 방향 구간 목록, -1 = 시작점 쪽 테두리, 1 = 먼 쪽 테두리). 둘레를 따라 차례로 돌아가며 쓴다.
	 * 사다리 가로대처럼 띠를 가로지르는 선과, 중간이 끊긴 선, 짧은 선을 섞어 글자처럼 보이게 한다.
	 */
	private static final double[][][] MARKS = {
			{{-0.7, 0.7}},
			{{-0.7, -0.1}, {0.15, 0.7}},
			{{-0.7, 0.7}},
			{{-0.25, 0.7}},
			{{-0.7, 0.25}},
			{{-0.7, -0.3}, {-0.05, 0.2}, {0.45, 0.7}},
	};

	private RuneRingShape() {
	}

	/**
	 * @param center 고리 중심 (카메라 기준 좌표, 빔 축 위)
	 * @param axis   빔 방향 (단위 벡터)
	 * @param right  axis에 수직인 단위 벡터
	 * @param up     axis, right에 수직인 단위 벡터
	 * @param radius 고리 반경
	 * @param spin   회전 각도 (라디안)
	 * @param color  고리 색 (0xRRGGBB)
	 * @param alpha  불투명도 (0~1)
	 */
	public static void draw(FxCanvas canvas, Vec3 center, Vec3 axis, Vec3 right, Vec3 up, RuneRings style,
			double radius, double spin, int color, float alpha) {
		if (radius <= 0.0 || alpha <= 0f) {
			return;
		}
		double half = style.bandWidth() / 2.0;
		int fill = FxCanvas.argb(color, style.fillAlpha() * alpha);
		int line = FxCanvas.argb(FxShapes.lerpColor(color, 0xFFFFFF, 0.45), alpha);

		for (int k = 0; k < SEGMENTS; k++) {
			double a0 = Math.PI * 2.0 * k / SEGMENTS + spin;
			double a1 = Math.PI * 2.0 * (k + 1) / SEGMENTS + spin;
			// 바탕
			canvas.quad(at(center, axis, right, up, a0, radius, -half), at(center, axis, right, up, a1, radius, -half),
					at(center, axis, right, up, a1, radius, half), at(center, axis, right, up, a0, radius, half), fill);
			// 양쪽 테두리 선
			double lw = style.lineWidth();
			strip(canvas, center, axis, right, up, a0, a1, radius, -half, -half + lw, line);
			strip(canvas, center, axis, right, up, a0, a1, radius, half - lw, half, line);
		}

		// 룬 무늬: 둘레를 따라 같은 간격으로, 띠를 가로지르는 짧은 선들
		int marks = Math.max(6, (int) Math.round(2.0 * Math.PI * radius / style.markSpacing()));
		double halfAngle = style.markWidth() / 2.0 / radius;
		for (int j = 0; j < marks; j++) {
			double a = Math.PI * 2.0 * j / marks + spin;
			for (double[] span : MARKS[j % MARKS.length]) {
				strip(canvas, center, axis, right, up, a - halfAngle, a + halfAngle, radius,
						span[0] * half, span[1] * half, line);
			}
		}
	}

	/** 고리 표면에서 각도 a0~a1, 띠 폭 방향 z0~z1 구간을 칠한다. */
	private static void strip(FxCanvas canvas, Vec3 center, Vec3 axis, Vec3 right, Vec3 up, double a0, double a1,
			double radius, double z0, double z1, int color) {
		canvas.quad(at(center, axis, right, up, a0, radius, z0), at(center, axis, right, up, a1, radius, z0),
				at(center, axis, right, up, a1, radius, z1), at(center, axis, right, up, a0, radius, z1), color);
	}

	private static Vec3 at(Vec3 center, Vec3 axis, Vec3 right, Vec3 up, double angle, double radius, double z) {
		return center.add(right.scale(Math.cos(angle) * radius)).add(up.scale(Math.sin(angle) * radius))
				.add(axis.scale(z));
	}
}

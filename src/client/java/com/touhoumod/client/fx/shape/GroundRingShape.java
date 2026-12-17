package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import net.minecraft.world.phys.Vec3;

/**
 * 바닥에 눕힌 빛 고리 ({@link com.touhoumod.client.render.FxLayer#GLOW}로 그릴 것).
 * 띠 가운데가 가장 밝고 안쪽, 바깥 가장자리로 갈수록 부드럽게 투명해진다.
 */
public final class GroundRingShape {
	private static final int SEGMENTS = 72;

	private GroundRingShape() {
	}

	/**
	 * @param center 고리 중심 (카메라 기준 좌표, 바닥 높이)
	 * @param radius 띠 가운데까지의 반경 (블록)
	 * @param width  띠 폭 (블록)
	 * @param color  색 (0xRRGGBB)
	 * @param alpha  가운데 불투명도 (0~1)
	 */
	public static void draw(FxCanvas canvas, Vec3 center, double radius, double width, int color, float alpha) {
		if (radius <= 0.0 || width <= 0.0 || alpha <= 0f) {
			return;
		}
		double inner = Math.max(0.0, radius - width / 2.0);
		double outer = radius + width / 2.0;
		int mid = FxCanvas.argb(color, alpha);
		int clear = FxCanvas.argb(color, 0f);
		for (int k = 0; k < SEGMENTS; k++) {
			double a0 = Math.PI * 2.0 * k / SEGMENTS;
			double a1 = Math.PI * 2.0 * (k + 1) / SEGMENTS;
			Vec3 d0 = new Vec3(Math.cos(a0), 0.0, Math.sin(a0));
			Vec3 d1 = new Vec3(Math.cos(a1), 0.0, Math.sin(a1));
			Vec3 i0 = center.add(d0.scale(inner));
			Vec3 i1 = center.add(d1.scale(inner));
			Vec3 m0 = center.add(d0.scale(radius));
			Vec3 m1 = center.add(d1.scale(radius));
			Vec3 o0 = center.add(d0.scale(outer));
			Vec3 o1 = center.add(d1.scale(outer));
			canvas.quad(i0, m0, m1, i1, clear, mid, mid, clear);
			canvas.quad(m0, o0, o1, m1, mid, clear, clear, mid);
		}
	}
}

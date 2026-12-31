package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import net.minecraft.world.phys.Vec3;

/** 가운데가 두껍고 양 끝이 뾰족한 세로 검기 한 줄기 ({@link com.touhoumod.client.render.FxLayer#GLOW}). */
public final class SlashMarkShape {
	private static final int STEPS = 16;

	private SlashMarkShape() {
	}

	/** @param length 전체 길이, halfWidth 가장 두꺼운 곳의 반폭 (블록) */
	public static void draw(FxCanvas canvas, Vec3 center, Vec3 right, Vec3 up, double length, double halfWidth, int core,
			int edge, float alpha) {
		int inner = FxCanvas.argb(core, alpha);
		int outer = FxCanvas.argb(edge, 0f);
		int middle = FxCanvas.argb(edge, alpha * 0.8f);
		for (int i = 0; i < STEPS; i++) {
			double v0 = -1.0 + 2.0 * i / STEPS;
			double v1 = -1.0 + 2.0 * (i + 1) / STEPS;
			Vec3 a = center.add(up.scale(v0 * length / 2.0));
			Vec3 b = center.add(up.scale(v1 * length / 2.0));
			double w0 = halfWidth * (1.0 - v0 * v0);
			double w1 = halfWidth * (1.0 - v1 * v1);
			for (int side = -1; side <= 1; side += 2) {
				canvas.quad(a, a.add(right.scale(side * w0)), b.add(right.scale(side * w1)), b, inner, middle, middle, inner);
				canvas.quad(a.add(right.scale(side * w0)), a.add(right.scale(side * w0 * 3.5)),
						b.add(right.scale(side * w1 * 3.5)), b.add(right.scale(side * w1)), middle, outer, outer, middle);
			}
		}
	}
}

package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;

/**
 * 금줄을 두른 돌기둥 (텐시 "요석", {@link com.touhoumod.client.render.FxLayer#SOLID}로 그릴 것). 궁극기가 아니라 물체라 주변 밝기를 따른다.
 * SOLID는 깊이를 기록하지 않으므로 카메라를 향한 면만 돌 → 금줄 → 종이 순서로 그린다.
 */
public final class KeystoneShape {
	private static final int SIDES = 20;
	/** 옆면 윤곽: 높이 비율과 반지름 비율. 위쪽이 살짝 둥글다. */
	private static final double[][] PROFILE = {{0.0, 1.0}, {0.25, 0.97}, {0.6, 0.94}, {0.82, 0.86}, {0.94, 0.72}, {1.0, 0.52}};
	private static final int STONE = 0x9AA0AC;
	private static final int STONE_DARK = 0x6E7482;
	private static final int STONE_TOP = 0xD4D8E2;
	private static final int ROPE = 0xE8CF92;
	private static final int ROPE_DARK = 0xB08A4A;
	private static final int PAPER = 0xF4F6FF;
	private static final double ROPE_AT = 0.6;
	private static final double ROPE_HALF = 0.09;
	private static final int PAPERS = 6;
	private static final int STRANDS = 40;

	private KeystoneShape() {
	}

	/**
	 * @param base  바닥 가운데 (카메라 기준 좌표)
	 * @param rise  솟은 정도 (0~1). 덜 솟은 만큼 땅속에 잠겨 있다
	 * @param light 밝기 (0~1)
	 */
	public static void draw(FxCanvas canvas, Vec3 base, double diameter, double height, double rise, float light) {
		double radius = diameter / 2.0;
		Vec3 bottom = base.add(0.0, height * (rise - 1.0), 0.0);
		for (int i = 0; i < SIDES; i++) {
			double a0 = Math.PI * 2.0 * i / SIDES;
			double a1 = Math.PI * 2.0 * (i + 1) / SIDES;
			float shade = light * (0.72f + 0.28f * (float) Math.cos((a0 + a1) / 2.0 - 0.8));
			if (i % 5 == 2) {
				shade *= 0.86f; // 돌의 결
			}
			double middle = (a0 + a1) / 2.0;
			for (int j = 0; j + 1 < PROFILE.length; j++) {
				double[] low = PROFILE[j];
				double[] high = PROFILE[j + 1];
				double lean = radius * (low[1] - high[1]) / (height * (high[0] - low[0])); // 위로 갈수록 좁아진 만큼 위를 본다
				if (!faces(at(bottom, radius * low[1], height * low[0], middle), middle, lean)) {
					continue;
				}
				int c0 = tint(stone(low[0]), shade);
				int c1 = tint(stone(high[0]), shade);
				canvas.quad(at(bottom, radius * low[1], height * low[0], a0), at(bottom, radius * low[1], height * low[0], a1),
						at(bottom, radius * high[1], height * high[0], a1), at(bottom, radius * high[1], height * high[0], a0),
						c0, c0, c1, c1);
			}
			double top = radius * PROFILE[PROFILE.length - 1][1];
			Vec3 center = bottom.add(0.0, height, 0.0);
			if (center.y < 0.0) {
				canvas.quad(center, at(bottom, top, height, a0), at(bottom, top, height, a1), center, tint(STONE_TOP, light));
			}
		}
		double outer = radius * 1.03;
		double y0 = height * ROPE_AT - ROPE_HALF;
		double y1 = height * ROPE_AT + ROPE_HALF;
		for (int i = 0; i < STRANDS; i++) { // 꼬아 놓은 금줄: 비스듬한 두 색 가닥
			double a0 = Math.PI * 2.0 * i / STRANDS;
			double a1 = Math.PI * 2.0 * (i + 1) / STRANDS;
			double slant = a1 - a0;
			if (faces(at(bottom, outer, y0, a1), a1, 0.0)) {
				float shade = light * (0.72f + 0.28f * (float) Math.cos(a1 - 0.8));
				canvas.quad(at(bottom, outer, y0, a0), at(bottom, outer, y0, a1), at(bottom, outer, y1, a1 + slant),
						at(bottom, outer, y1, a0 + slant), tint(i % 2 == 0 ? ROPE : ROPE_DARK, shade));
			}
		}
		for (int i = 0; i < PAPERS; i++) {
			double angle = Math.PI * 2.0 * (i + 0.5) / PAPERS;
			if (faces(at(bottom, outer, y0, angle), angle, 0.0)) {
				paper(canvas, bottom, radius * 1.04, y0, angle, tint(PAPER, light));
			}
		}
	}

	/** angle 쪽을 보는 면(위로 lean만큼 기울어짐)의 한 점 p가 카메라(원점)를 향하는지. */
	private static boolean faces(Vec3 p, double angle, double lean) {
		return Math.cos(angle) * p.x + Math.sin(angle) * p.z + lean * p.y < 0.0;
	}

	/** 금줄에 늘어진 지그재그 종이. */
	private static void paper(FxCanvas canvas, Vec3 bottom, double radius, double top, double angle, int color) {
		double half = 0.07 / radius;
		for (int k = 0; k < 3; k++) {
			double shift = angle + (k % 2 == 0 ? -half * 0.6 : half * 0.6);
			double y1 = top - 0.14 * k;
			double y0 = y1 - 0.15;
			canvas.quad(at(bottom, radius, y0, shift - half), at(bottom, radius, y0, shift + half),
					at(bottom, radius, y1, shift + half), at(bottom, radius, y1, shift - half), color);
		}
	}

	private static int stone(double k) {
		return k < 0.6 ? ARGB.linearLerp((float) (k / 0.6), STONE_DARK, STONE)
				: ARGB.linearLerp((float) ((k - 0.6) / 0.4), STONE, STONE_TOP);
	}

	private static int tint(int rgb, float light) {
		int r = Math.min(255, (int) ((rgb >> 16 & 255) * light));
		int g = Math.min(255, (int) ((rgb >> 8 & 255) * light));
		int b = Math.min(255, (int) ((rgb & 255) * light));
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	private static Vec3 at(Vec3 bottom, double radius, double y, double angle) {
		return bottom.add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
	}
}

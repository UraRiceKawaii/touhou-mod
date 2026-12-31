package com.touhoumod.client.fx;

import com.touhoumod.client.render.FxCanvas;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/**
 * 방패에 가려진 부분을 빼고 그리는 붓. 다른 붓을 감싸서 쓰므로 모양 코드는 바꿀 필요가 없다.
 * 경계에 걸친 사각형은 잘게 나눠, 조각마다 가려졌는지 본다.
 */
final class CutCanvas implements FxCanvas {
	/** 경계에서 나눈 조각 한 변의 최대 크기 (블록)와, 한 변을 나누는 최대 수. */
	private static final double PIECE = 0.06;
	private static final int MAX_PIECES = 48;

	private final FxCanvas canvas;
	private final Predicate<Vec3> hidden;

	/** @param hidden 카메라 기준 좌표의 점이 가려졌는지 */
	CutCanvas(FxCanvas canvas, Predicate<Vec3> hidden) {
		this.canvas = canvas;
		this.hidden = hidden;
	}

	@Override
	public void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ca, int cb, int cc, int cd) {
		int count = (hidden.test(a) ? 1 : 0) + (hidden.test(b) ? 1 : 0) + (hidden.test(c) ? 1 : 0)
				+ (hidden.test(d) ? 1 : 0) + (hidden.test(a.add(b).add(c).add(d).scale(0.25)) ? 1 : 0);
		if (count == 5) {
			return;
		}
		if (count == 0) {
			canvas.quad(a, b, c, d, ca, cb, cc, cd);
			return;
		}
		int nu = pieces(Math.max(a.distanceTo(b), d.distanceTo(c)));
		int nv = pieces(Math.max(a.distanceTo(d), b.distanceTo(c)));
		for (int i = 0; i < nu; i++) {
			for (int j = 0; j < nv; j++) {
				double u0 = (double) i / nu;
				double u1 = (double) (i + 1) / nu;
				double v0 = (double) j / nv;
				double v1 = (double) (j + 1) / nv;
				if (!hidden.test(at(a, b, c, d, (u0 + u1) / 2.0, (v0 + v1) / 2.0))) {
					canvas.quad(at(a, b, c, d, u0, v0), at(a, b, c, d, u1, v0), at(a, b, c, d, u1, v1),
							at(a, b, c, d, u0, v1), color(ca, cb, cc, cd, u0, v0), color(ca, cb, cc, cd, u1, v0),
							color(ca, cb, cc, cd, u1, v1), color(ca, cb, cc, cd, u0, v1));
				}
			}
		}
	}

	private static int pieces(double size) {
		return Math.max(1, Math.min(MAX_PIECES, (int) Math.ceil(size / PIECE)));
	}

	private static Vec3 at(Vec3 a, Vec3 b, Vec3 c, Vec3 d, double u, double v) {
		return a.lerp(b, u).lerp(d.lerp(c, u), v);
	}

	private static int color(int a, int b, int c, int d, double u, double v) {
		return ARGB.linearLerp((float) v, ARGB.linearLerp((float) u, a, b), ARGB.linearLerp((float) u, d, c));
	}
}

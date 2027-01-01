package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import net.minecraft.world.phys.Vec3;

/**
 * 어느 방향으로든 기울일 수 있는 빛 문양 조각들 ({@link com.touhoumod.client.render.FxLayer#GLOW}로 그릴 것): 고리, 별 모양 선, 수정 조각.
 * 문양이 놓이는 면은 서로 수직인 두 단위 벡터 u, v로 정한다 (바닥이면 x축과 z축).
 */
public final class SigilShape {
	public static final Vec3 X = new Vec3(1.0, 0.0, 0.0);
	public static final Vec3 Z = new Vec3(0.0, 0.0, 1.0);
	private static final int SEGMENTS = 48;

	private SigilShape() {
	}

	/** 면 위에서 angle(라디안) 방향. */
	public static Vec3 direction(Vec3 u, Vec3 v, double angle) {
		return u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
	}

	/** 고리: 가운데가 가장 밝고 양 가장자리로 투명해진다. */
	public static void ring(FxCanvas canvas, Vec3 center, Vec3 u, Vec3 v, double radius, double width, int color,
			float alpha) {
		if (radius <= 0.0 || alpha <= 0f) {
			return;
		}
		int mid = FxCanvas.argb(color, alpha);
		int clear = FxCanvas.argb(color, 0f);
		Vec3 d0 = u;
		for (int i = 1; i <= SEGMENTS; i++) {
			Vec3 d1 = direction(u, v, Math.PI * 2.0 * i / SEGMENTS);
			Vec3 m0 = center.add(d0.scale(radius));
			Vec3 m1 = center.add(d1.scale(radius));
			double in = Math.max(0.0, radius - width / 2.0);
			double out = radius + width / 2.0;
			canvas.quad(center.add(d0.scale(in)), m0, m1, center.add(d1.scale(in)), clear, mid, mid, clear);
			canvas.quad(m0, center.add(d0.scale(out)), center.add(d1.scale(out)), m1, mid, clear, clear, mid);
			d0 = d1;
		}
	}

	/** 꼭짓점 points개를 step칸씩 건너 이은 별 (8, 3이면 팔각별). */
	public static void star(FxCanvas canvas, Vec3 center, Vec3 u, Vec3 v, double radius, int points, int step,
			double turn, double width, int color, float alpha) {
		Vec3 normal = u.cross(v);
		int argb = FxCanvas.argb(color, alpha);
		for (int i = 0; i < points; i++) {
			Vec3 a = center.add(direction(u, v, turn + Math.PI * 2.0 * i / points).scale(radius));
			Vec3 b = center.add(direction(u, v, turn + Math.PI * 2.0 * (i + step) / points).scale(radius));
			Vec3 side = b.subtract(a).cross(normal).normalize().scale(width / 2.0);
			canvas.quad(a.subtract(side), b.subtract(side), b.add(side), a.add(side), argb);
		}
	}

	/**
	 * 양 끝이 뾰족한 수정 조각: 분홍 빛을 두른 하얀 마름모.
	 *
	 * @param from  안쪽 끝
	 * @param along 뻗는 방향 (단위 벡터)
	 * @param side  폭 방향 (단위 벡터)
	 */
	public static void crystal(FxCanvas canvas, Vec3 from, Vec3 along, Vec3 side, double length, double width, int core,
			int glow, float alpha) {
		diamond(canvas, from.subtract(along.scale(length * 0.12)), along, side, length * 1.24, width * 2.4, glow,
				alpha * 0.45f);
		diamond(canvas, from, along, side, length, width, core, alpha);
	}

	private static void diamond(FxCanvas canvas, Vec3 from, Vec3 along, Vec3 side, double length, double width,
			int color, float alpha) {
		Vec3 wide = from.add(along.scale(length * 0.3));
		Vec3 half = side.scale(width / 2.0);
		int argb = FxCanvas.argb(color, alpha);
		canvas.quad(from, wide.add(half), from.add(along.scale(length)), wide.subtract(half), argb);
	}

	/** 허공에 뜬 수정 조각: 늘 보는 사람 쪽으로 넓은 면을 보인다 (카메라가 원점). */
	public static void floatingCrystal(FxCanvas canvas, Vec3 center, Vec3 along, double length, double width, int core,
			int glow, float alpha) {
		Vec3 side = along.cross(center);
		if (side.lengthSqr() > 1.0E-8 && alpha > 0f) {
			crystal(canvas, center.subtract(along.scale(length / 2.0)), along, side.normalize(), length, width, core, glow,
					alpha);
		}
	}
}

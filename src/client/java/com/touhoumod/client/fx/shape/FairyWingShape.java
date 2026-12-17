package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import net.minecraft.world.phys.Vec3;

/**
 * 반투명 요정 날개 한 쌍 ({@link com.touhoumod.client.render.FxLayer#GLOW}로 그릴 것).
 * 한쪽에 큰 위 날개와 작은 아래 날개가 있다. 뿌리(등)에서 바깥으로 색이 옅어지고, 테두리는 밝게 빛난다.
 * 날개 판은 뿌리를 지나는 세로축을 중심으로 돌아간다: sweep 0도 = 양옆으로 활짝, 90도 = 뒤로 접힘, 음수 = 앞으로 넘어감.
 */
public final class FairyWingShape {
	/** 위 날개 테두리 (바깥 방향, 위 방향 블록, 크기 1 기준). 뿌리(0, 0)에서 시작해 한 바퀴. */
	private static final double[][] UPPER = {
			{0.0, 0.0}, {0.22, 0.32}, {0.55, 0.78}, {0.95, 1.12}, {1.3, 1.22}, {1.52, 1.08}, {1.55, 0.8},
			{1.35, 0.45}, {0.95, 0.18}, {0.5, 0.02}};
	/** 아래 날개 테두리. */
	private static final double[][] LOWER = {
			{0.0, 0.0}, {0.42, -0.08}, {0.8, -0.3}, {1.02, -0.58}, {0.98, -0.85}, {0.75, -0.92}, {0.48, -0.7},
			{0.22, -0.38}};
	/** 날개 테두리 빛 띠 두께 (날개 크기 비율). */
	private static final double EDGE = 0.07;

	private FairyWingShape() {
	}

	/**
	 * @param root       양 날개 뿌리 (등 가운데, 카메라 기준 좌표)
	 * @param right      몸의 오른쪽 방향 (수평, 단위 벡터)
	 * @param back       몸의 뒤쪽 방향 (수평, 단위 벡터)
	 * @param sweepDeg   날개 판 각도 (도)
	 * @param lift       날개 끝을 위로 들어 올리는 정도 (-1~1, 파닥일 때 위아래 움직임)
	 * @param scale      크기 (블록)
	 * @param inner      안쪽 색 (0xRRGGBB)
	 * @param outer      바깥쪽 색 (0xRRGGBB)
	 * @param edge       테두리 빛 색 (0xRRGGBB)
	 * @param alpha      불투명도 (0~1)
	 */
	public static void draw(FxCanvas canvas, Vec3 root, Vec3 right, Vec3 back, double sweepDeg, double lift,
			double scale, int inner, int outer, int edge, float alpha) {
		if (alpha <= 0.01f || scale <= 0.01) {
			return;
		}
		for (int side = -1; side <= 1; side += 2) {
			double sweep = Math.toRadians(sweepDeg);
			// 날개 판의 바깥 방향 (몸 옆 → 뒤로 sweep만큼 돌아감)
			Vec3 out = right.scale(side * Math.cos(sweep)).add(back.scale(Math.sin(sweep)));
			Vec3 offset = right.scale(side * 0.08); // 등 가운데에서 살짝 옆
			wing(canvas, root.add(offset), out, lift, scale, UPPER, inner, outer, edge, alpha);
			wing(canvas, root.add(offset).add(0.0, -0.05, 0.0), out, lift * 0.6, scale * 0.95, LOWER, inner, outer,
					edge, alpha * 0.9f);
		}
	}

	private static void wing(FxCanvas canvas, Vec3 root, Vec3 out, double lift, double scale, double[][] outline,
			int inner, int outer, int edge, float alpha) {
		int n = outline.length;
		Vec3[] points = new Vec3[n];
		for (int i = 0; i < n; i++) {
			points[i] = point(root, out, outline[i][0], outline[i][1], lift, scale);
		}
		Vec3 center = point(root, out, centroid(outline, 0), centroid(outline, 1), lift, scale);

		// 바깥 빛 (조금 크게, 옅게)
		int haloIn = FxCanvas.argb(outer, alpha * 0.25f);
		int haloOut = FxCanvas.argb(outer, 0f);
		for (int i = 0; i < n; i++) {
			Vec3 a = points[i];
			Vec3 b = points[(i + 1) % n];
			Vec3 a2 = center.add(a.subtract(center).scale(1.16));
			Vec3 b2 = center.add(b.subtract(center).scale(1.16));
			canvas.quad(a, b, b2, a2, haloIn, haloIn, haloOut, haloOut);
		}
		// 날개 막: 뿌리 쪽은 밝고 바깥은 옅은 초록
		int c = FxCanvas.argb(inner, alpha * 0.85f);
		int rim = FxCanvas.argb(outer, alpha * 0.55f);
		for (int i = 0; i < n; i++) {
			Vec3 a = points[i];
			Vec3 b = points[(i + 1) % n];
			canvas.quad(center, a, b, b, c, rim, rim, rim);
		}
		// 테두리 빛 띠
		int e = FxCanvas.argb(edge, Math.min(1f, alpha * 1.3f));
		int eIn = FxCanvas.argb(edge, 0f);
		for (int i = 0; i < n; i++) {
			Vec3 a = points[i];
			Vec3 b = points[(i + 1) % n];
			Vec3 aIn = a.add(center.subtract(a).scale(EDGE / Math.max(EDGE, a.distanceTo(center) / scale)));
			Vec3 bIn = b.add(center.subtract(b).scale(EDGE / Math.max(EDGE, b.distanceTo(center) / scale)));
			canvas.quad(a, b, bIn, aIn, e, e, eIn, eIn);
		}
	}

	/** 날개 판 위의 점: 바깥 x, 위 y. 바깥으로 갈수록 lift만큼 위아래로 휜다. */
	private static Vec3 point(Vec3 root, Vec3 out, double x, double y, double lift, double scale) {
		double bend = lift * x * x * 0.35;
		return root.add(out.scale(x * scale)).add(0.0, (y + bend) * scale, 0.0);
	}

	private static double centroid(double[][] outline, int axis) {
		double sum = 0.0;
		for (double[] p : outline) {
			sum += p[axis];
		}
		return sum / outline.length;
	}
}

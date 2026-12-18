package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import net.minecraft.world.phys.Vec3;

/**
 * 세워 둔 방패 한 장 ({@link com.touhoumod.client.render.FxLayer#SOLID}로 그릴 것): 테두리 색 판 위에 바탕 색 판,
 * 그 위 가운데에 단풍잎 무늬. 위는 평평하고 아래는 뾰족한 방패 모양이다.
 *
 * <p>무늬와 바탕은 판 앞뒤 양쪽에 조금씩 띄워 그리므로 어느 쪽에서 봐도 보인다. 반투명일 때 먼 면이 겹쳐 비치지 않게
 * 카메라에 가까운 쪽부터 그린다 (좌표는 카메라 기준이라 카메라가 원점).
 */
public final class ShieldShape {
	/** 방패 윤곽 (너비, 높이의 반을 1로 둔 좌표, 오른쪽 위에서 시작해 시계 방향 반 바퀴, 왼쪽은 대칭). */
	private static final double[][] RIGHT_HALF = {
			{1.0, 1.0}, {1.0, -0.1}, {0.93, -0.38}, {0.78, -0.62}, {0.55, -0.82}, {0.28, -0.95}, {0.0, -1.0}};
	/**
	 * 단풍잎 윤곽 (각도(도), 반지름): 위쪽 큰 잎부터 시계 방향으로 한 바퀴. 가운데에서 모든 점이 보이는 별 모양이라
	 * 가운데에서 부채꼴로 채울 수 있다. 반지름 1 = 무늬 크기의 반.
	 */
	private static final double[][] LEAF = {
			{90, 1.0}, {74, 0.46}, {55, 0.8}, {42, 0.5}, {24, 0.88}, {6, 0.46}, {-14, 0.64}, {-38, 0.32},
			{-90, 0.24},
			{-142, 0.32}, {-166, 0.64}, {174, 0.46}, {156, 0.88}, {138, 0.5}, {125, 0.8}, {106, 0.46}};
	/** 판끼리, 판과 무늬 사이를 띄우는 거리 (블록, 겹쳐서 깜빡이지 않게). */
	private static final double GAP = 0.004;
	/** 단풍잎 가운데 높이 (방패 높이의 반 비율, 가운데보다 조금 위). 잎자루 길이, 굵기 (무늬 크기 비율). */
	private static final double LEAF_RAISE = 0.12;
	private static final double STEM_LENGTH = 0.55;
	private static final double STEM_WIDTH = 0.05;

	private ShieldShape() {
	}

	/**
	 * @param center     방패 가운데 (카메라 기준 좌표)
	 * @param right      방패 평면의 오른쪽 방향 (단위 벡터)
	 * @param up         방패 평면의 위쪽 방향 (단위 벡터)
	 * @param front      방패 앞면 방향 (단위 벡터, 판과 수직)
	 * @param width      너비 (블록)
	 * @param height     높이 (블록)
	 * @param border     테두리 두께 (블록)
	 * @param emblemSize 단풍잎 크기 (너비 비율)
	 * @param alpha      불투명도 (0~1)
	 */
	public static void draw(FxCanvas canvas, Vec3 center, Vec3 right, Vec3 up, Vec3 front, double width,
			double height, double border, double emblemSize, int plateColor, int borderColor, int emblemColor,
			float alpha) {
		if (alpha <= 0.01f) {
			return;
		}
		double hw = width / 2.0;
		double hh = height / 2.0;
		double[][] outer = outline(hw, hh);
		double[][] inner = outline(Math.max(0.01, hw - border), Math.max(0.01, hh - border));
		double leafRadius = emblemSize * hw;
		double[][] leaf = leaf(leafRadius, hh * LEAF_RAISE);

		int borderArgb = FxCanvas.argb(borderColor, alpha);
		int plateArgb = FxCanvas.argb(plateColor, alpha);
		int emblemArgb = FxCanvas.argb(emblemColor, alpha);

		// 카메라(원점)가 앞면 쪽에 있으면 앞면 무늬부터, 뒷면 쪽이면 뒷면 무늬부터 (가까운 면부터 그림)
		double near = center.scale(-1.0).dot(front) >= 0.0 ? 1.0 : -1.0;
		Vec3 nearFace = front.scale(near);
		emblem(canvas, center.add(nearFace.scale(GAP * 2)), right, up, leaf, leafRadius, hh, emblemArgb);
		fan(canvas, center.add(nearFace.scale(GAP)), right, up, inner, plateArgb);
		fan(canvas, center, right, up, outer, borderArgb);
		fan(canvas, center.subtract(nearFace.scale(GAP)), right, up, inner, plateArgb);
		emblem(canvas, center.subtract(nearFace.scale(GAP * 2)), right, up, leaf, leafRadius, hh, emblemArgb);
	}

	/** 방패 윤곽 (블록, 오른쪽 위에서 시작해 한 바퀴). */
	private static double[][] outline(double hw, double hh) {
		int n = RIGHT_HALF.length;
		double[][] points = new double[n * 2 - 1][];
		for (int i = 0; i < n; i++) {
			points[i] = new double[]{RIGHT_HALF[i][0] * hw, RIGHT_HALF[i][1] * hh};
		}
		// 왼쪽: 아래 끝 다음부터 왼쪽 위까지 (아래 끝 점은 이미 있음, 대칭)
		for (int i = n - 2; i >= 0; i--) {
			points[n + (n - 2 - i)] = new double[]{-RIGHT_HALF[i][0] * hw, RIGHT_HALF[i][1] * hh};
		}
		return points;
	}

	/** 단풍잎 윤곽 (블록, 무늬 가운데가 방패 가운데에서 raise만큼 위). */
	private static double[][] leaf(double radius, double raise) {
		double[][] points = new double[LEAF.length][];
		for (int i = 0; i < LEAF.length; i++) {
			double angle = Math.toRadians(LEAF[i][0]);
			points[i] = new double[]{Math.cos(angle) * LEAF[i][1] * radius, Math.sin(angle) * LEAF[i][1] * radius + raise};
		}
		return points;
	}

	/** 단풍잎 + 아래로 뻗은 잎자루. */
	private static void emblem(FxCanvas canvas, Vec3 center, Vec3 right, Vec3 up, double[][] leaf, double radius,
			double hh, int argb) {
		double raise = hh * LEAF_RAISE;
		fan(canvas, center.add(up.scale(raise)), right, up, shift(leaf, -raise), argb);
		double half = STEM_WIDTH * radius;
		double top = raise - 0.2 * radius;
		double bottom = raise - (0.2 + STEM_LENGTH) * radius;
		canvas.quad(at(center, right, up, -half, top), at(center, right, up, half, top),
				at(center, right, up, half, bottom), at(center, right, up, -half, bottom), argb);
	}

	private static double[][] shift(double[][] points, double dy) {
		double[][] moved = new double[points.length][];
		for (int i = 0; i < points.length; i++) {
			moved[i] = new double[]{points[i][0], points[i][1] + dy};
		}
		return moved;
	}

	/** origin에서 윤곽의 점들로 부채꼴 삼각형을 채운다 (origin에서 모든 점이 보이는 모양만). */
	private static void fan(FxCanvas canvas, Vec3 origin, Vec3 right, Vec3 up, double[][] points, int argb) {
		int n = points.length;
		for (int i = 0; i < n; i++) {
			double[] a = points[i];
			double[] b = points[(i + 1) % n];
			Vec3 pa = at(origin, right, up, a[0], a[1]);
			Vec3 pb = at(origin, right, up, b[0], b[1]);
			canvas.quad(origin, pa, pb, pb, argb); // 삼각형 (마지막 꼭짓점을 겹침)
		}
	}

	private static Vec3 at(Vec3 origin, Vec3 right, Vec3 up, double x, double y) {
		return origin.add(right.scale(x)).add(up.scale(y));
	}
}

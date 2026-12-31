package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;

/**
 * 가운데 방패에서 양옆으로 펼쳐지는 방어막 (호시노 "방어태세 강화", {@link com.touhoumod.client.render.FxLayer#GLOW}로 그릴 것).
 * 높이는 일정하고 평평하며, 끝부분만 세운 사람 쪽으로 살짝 휜다. 바깥 모서리는 안쪽으로 비스듬히 둥글게 깎인다. 안쪽은 분홍 반투명,
 * 테두리는 하얗게 빛난다. 휘어지고 깎인 모습은 그림일 뿐이고 막는 판정은 평평한 네모다.
 */
public final class BarrierWingShape {
	/** 끝에서 휘어지는 부분의 가로 길이와, 맨 끝이 뒤로 휜 거리 (블록). 그 안쪽은 평평하다. */
	private static final double BEND_WIDTH = 1.3;
	private static final double BEND = 0.5;
	/** 바깥 모서리가 깎인 가로 길이와, 위쪽, 아래쪽 모서리가 깎인 세로 길이 (블록). */
	private static final double CORNER_WIDTH = 0.7;
	private static final double TOP_CORNER = 0.6;
	private static final double BOTTOM_CORNER = 0.35;
	/** 모서리의 둥근 정도 (1 = 곧은 빗금, 2 = 완전히 둥근 모서리). */
	private static final double ROUNDNESS = 1.5;

	private static final int UPPER_RGB = 0xFF8CC4;
	private static final int LOWER_RGB = 0xFF7ABB;
	private static final int EDGE_RGB = 0xFFF0F8;
	/** 테두리 빛이 번지는 폭 (블록)과, 안쪽 대비 테두리 불투명도. */
	private static final double EDGE_WIDTH = 0.22;
	private static final float EDGE_BOOST = 1.6f;


	/** 에너지 방패의 앞뒤 두께 (블록)와, 두께가 보이는 옆면 색. */
	private static final double THICKNESS = 0.18;
	private static final int RIM_RGB = 0xFF9CCB;
	/** 바깥 윤곽선: 진한 바깥 줄과 밝은 안쪽 줄의 색과 굵기 (블록), 안쪽 대비 불투명도. */
	private static final int LINE_RGB = 0xC4256F;
	private static final int INNER_LINE_RGB = 0xFFFFFF;
	private static final double LINE_WIDTH = 0.09;
	private static final double INNER_LINE_WIDTH = 0.05;
	private static final float LINE_BOOST = 2.2f;
	/** 모서리 곡선을 나누는 수. */
	private static final int CORNER_STEPS = 14;

	/** 가로, 세로를 나누는 자리 (테두리 쪽을 촘촘하게). */
	private static final double[] ACROSS = {0.0, 0.06, 0.14, 0.24, 0.34, 0.44, 0.54, 0.62, 0.68, 0.74, 0.8, 0.85, 0.89,
			0.92, 0.945, 0.965, 0.98, 0.99, 0.996, 1.0};
	private static final double[] UPWARD = {0.0, 0.01, 0.025, 0.045, 0.07, 0.12, 0.22, 0.36, 0.5, 0.64, 0.78, 0.88, 0.93,
			0.955, 0.975, 0.99, 1.0};

	private BarrierWingShape() {
	}

	/**
	 * @param bottom    방패 아래쪽 변의 가운데 (카메라 기준 좌표)
	 * @param right     오른쪽 (단위 벡터)
	 * @param forward   방패가 향한 쪽 (단위 벡터)
	 * @param halfWidth 가운데에서 끝까지 (블록)
	 * @param inner     가운데 방패가 차지하는 반폭 (블록). 그 바깥부터 그린다
	 * @param open      펼쳐진 정도 (0~1)
	 */
	public static void draw(FxCanvas canvas, Vec3 bottom, Vec3 right, Vec3 forward, double halfWidth, double height,
			double inner, double open, float alpha) {
		for (int side = -1; side <= 1; side += 2) {
			Wing wing = new Wing(bottom, right.scale(side), forward, halfWidth, height, inner, open);
			// 앞면과 뒷면. 두 장이 겹쳐 보여도 한 장일 때와 같은 진하기가 되게 나눈다
			float face = (float) (1.0 - Math.sqrt(1.0 - Math.min(1f, alpha)));
			for (int s = -1; s <= 1; s += 2) {
				Wing plate = wing.lifted(s * THICKNESS / 2.0);
				for (int i = 0; i + 1 < ACROSS.length; i++) {
					for (int j = 0; j + 1 < UPWARD.length; j++) {
						double u0 = ACROSS[i];
						double u1 = ACROSS[i + 1];
						double v0 = UPWARD[j];
						double v1 = UPWARD[j + 1];
						canvas.quad(plate.at(u0, v0), plate.at(u1, v0), plate.at(u1, v1), plate.at(u0, v1),
								plate.color(u0, v0, face), plate.color(u1, v0, face), plate.color(u1, v1, face),
								plate.color(u0, v1, face));
					}
				}
			}
			float line = Math.min(1f, alpha * LINE_BOOST);
			Wing front = wing.lifted(THICKNESS / 2.0);
			Wing back = wing.lifted(-THICKNESS / 2.0);
			for (Wing plate : new Wing[] {back, front}) {
				outline(canvas, plate, 0.0, LINE_WIDTH, FxCanvas.argb(LINE_RGB, line));
				outline(canvas, plate, LINE_WIDTH, LINE_WIDTH + INNER_LINE_WIDTH, FxCanvas.argb(INNER_LINE_RGB, line));
			}
			rim(canvas, front, back, FxCanvas.argb(RIM_RGB, line));
		}
	}

	/** 한쪽 날개. u = 가운데 방패 쪽 0 → 끝 1, v = 아래 0 → 위 1. */
	private record Wing(Vec3 bottom, Vec3 out, Vec3 forward, double halfWidth, double height, double inner, double open) {
		/** 앞으로 distance만큼 옮긴 같은 날개. */
		Wing lifted(double distance) {
			return new Wing(bottom.add(forward.scale(distance)), out, forward, halfWidth, height, inner, open);
		}

		/** 뒤로 휜 거리: 평평한 부분 0 → 맨 끝 BEND. */
		double bend(double u) {
			double k = Math.max(0.0, 1.0 - (1.0 - u) * (halfWidth - inner) / BEND_WIDTH);
			return BEND * k * k;
		}

		/** 모서리에서 깎인 비율: 모서리 시작 0 → 맨 끝 1. */
		double corner(double u) {
			double k = Math.max(0.0, 1.0 - (1.0 - u) * (halfWidth - inner) / CORNER_WIDTH);
			return 1.0 - Math.pow(1.0 - Math.pow(k, ROUNDNESS), 1.0 / ROUNDNESS);
		}

		double low(double u) {
			return BOTTOM_CORNER * corner(u);
		}

		double high(double u) {
			return height - TOP_CORNER * corner(u);
		}

		Vec3 place(double u, double y) {
			double x = inner + (halfWidth - inner) * u * open;
			return bottom.add(out.scale(x)).add(forward.scale(-bend(u) * open)).add(0.0, y, 0.0);
		}

		Vec3 at(double u, double v) {
			return place(u, low(u) + (high(u) - low(u)) * v);
		}

		int color(double u, double v, float alpha) {
			double tall = high(u) - low(u);
			double nearest = Math.min(Math.min(v, 1.0 - v) * tall, (1.0 - u) * (halfWidth - inner));
			float edge = (float) Math.exp(-nearest / EDGE_WIDTH * 1.5);
			int body = ARGB.linearLerp((float) v, LOWER_RGB | 0xFF000000, UPPER_RGB | 0xFF000000);
			int rgb = ARGB.linearLerp(edge, body, EDGE_RGB | 0xFF000000);
			return FxCanvas.argb(rgb & 0xFFFFFF, Math.min(1f, alpha * (1f + (EDGE_BOOST - 1f) * edge)));
		}
	}

	/** 가운데 방패에서 양옆 판보다 튀어나온 부분에도 같은 윤곽선을 바깥쪽으로 두른다. width, height = 방패 전체 크기. */
	public static void outlineCenter(FxCanvas canvas, PixelReliefShape center, Vec3 bottom, Vec3 right, double width,
			double height, float alpha) {
		int color = FxCanvas.argb(LINE_RGB, Math.min(1f, alpha * LINE_BOOST));
		for (PixelReliefShape.Edge e : center.outline()) {
			// 윗변은 모서리를 채우게 양옆으로 선 굵기만큼 늘인다 (맨 끝 칸만)
			double grow0 = e.ny() != 0 && center.outline().stream().anyMatch(o -> o.nx() < 0 && o.x0() == e.x0() && o.y1() == e.y0())
					? LINE_WIDTH : 0.0;
			double grow1 = e.ny() != 0 && center.outline().stream().anyMatch(o -> o.nx() > 0 && o.x0() == e.x1() && o.y1() == e.y0())
					? LINE_WIDTH : 0.0;
			Vec3 a = bottom.add(right.scale(e.x0() * width - grow0)).add(0.0, e.y0() * height, 0.0);
			Vec3 b = bottom.add(right.scale(e.x1() * width + grow1)).add(0.0, e.y1() * height, 0.0);
			Vec3 out = right.scale(e.nx() * LINE_WIDTH).add(0.0, e.ny() * LINE_WIDTH, 0.0);
			canvas.quad(a, b, b.add(out), a.add(out), color);
		}
	}

	/** 날개의 바깥 윤곽(아래 → 모서리 → 옆 → 모서리 → 위)을 따라, 가장자리에서 from~to만큼 안쪽에 그리는 선. */
	private static void outline(FxCanvas canvas, Wing wing, double from, double to, int color) {
		Vec3[] outer = contour(wing, from);
		Vec3[] inner = contour(wing, to);
		for (int i = 0; i + 1 < outer.length; i++) {
			canvas.quad(outer[i], outer[i + 1], inner[i + 1], inner[i], color);
		}
	}

	/** 앞면과 뒷면의 가장자리를 잇는 옆면. */
	private static void rim(FxCanvas canvas, Wing front, Wing back, int color) {
		Vec3[] a = contour(front, 0.0);
		Vec3[] b = contour(back, 0.0);
		for (int i = 0; i + 1 < a.length; i++) {
			canvas.quad(a[i], a[i + 1], b[i + 1], b[i], color);
		}
	}

	/** 날개의 바깥 윤곽을 따라 가장자리에서 inset만큼 안쪽을 지나는 점들. */
	private static Vec3[] contour(Wing wing, double inset) {
		double span = wing.halfWidth - wing.inner;
		int n = CORNER_STEPS;
		double[][] path = new double[2 * (n + 1) + 2][]; // (가운데 방패에서의 거리, 높이)
		path[0] = new double[] {0.0, 0.0};
		path[path.length - 1] = new double[] {0.0, wing.height};
		for (int i = 0; i <= n; i++) {
			double angle = Math.PI / 2.0 * i / n;
			double x = span - CORNER_WIDTH + CORNER_WIDTH * Math.pow(Math.sin(angle), 2.0 / ROUNDNESS);
			double cut = 1.0 - Math.pow(Math.max(0.0, Math.cos(angle)), 2.0 / ROUNDNESS);
			path[1 + i] = new double[] {x, BOTTOM_CORNER * cut};
			path[path.length - 2 - i] = new double[] {x, wing.height - TOP_CORNER * cut};
		}
		Vec3[] points = new Vec3[path.length];
		for (int i = 0; i < path.length; i++) {
			double[] before = path[Math.max(0, i - 1)];
			double[] after = path[Math.min(path.length - 1, i + 1)];
			double dx = i == 0 || i == path.length - 1 ? 0.0 : after[0] - before[0];
			double dy = after[1] - before[1];
			double nx = i == 0 || i == path.length - 1 ? 0.0 : -dy; // 진행 방향의 왼쪽 = 안쪽
			double ny = i == 0 ? 1.0 : i == path.length - 1 ? -1.0 : dx;
			double length = Math.max(1.0E-6, Math.hypot(nx, ny));
			nx /= length;
			ny /= length;
			points[i] = wing.place((path[i][0] + nx * inset) / span, path[i][1] + ny * inset);
		}
		return points;
	}
}

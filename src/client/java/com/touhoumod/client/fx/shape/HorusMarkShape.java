package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 호시노의 문양 ({@link com.touhoumod.client.render.FxLayer#GLOW}로 그릴 것): 굵은 안쪽 고리, 얇은 가운데 고리, 좌우가 끊기고 끝이 옆으로
 * 꺾인 바깥 고리, 끊긴 자리 양옆의 뾰족한 빛. 흰색 면에 분홍 테두리가 있고 둘레로 분홍 빛이 번진다.
 * 크기는 바깥 고리의 바깥쪽 반지름이 1이고, 양옆의 빛은 {@link #TIP}까지 뻗는다.
 */
public final class HorusMarkShape {
	// 그림(hoshino.png)에서 잰 비율
	private static final double INNER_IN = 0.39;
	private static final double INNER_OUT = 0.485;
	private static final double MIDDLE_IN = 0.663;
	private static final double MIDDLE_OUT = 0.705;
	private static final double OUTER_IN = 0.895;
	/** 바깥 고리가 끊기는 높이, 꺾인 끝의 윗변, 꺾인 끝이 뻗는 거리. */
	private static final double GAP = 0.19;
	private static final double ARM_TOP = 0.316;
	private static final double ARM_END = 1.084;
	private static final double SPIKE_START = 0.863;
	public static final double TIP = 1.62;
	private static final double SPIKE_HALF = 0.063;

	private static final double LINE_HALF = 0.012;
	private static final double GLOW = 0.1;

	private static final int FILL = 0;
	private static final int LINE = 1;
	private static final int HALO = 2;
	private static final int CLEAR = 3;

	/** 바닥의 높이: 중심에서 (x, z)만큼 떨어진 곳이 중심보다 얼마나 높은지 (블록). */
	@FunctionalInterface
	public interface Ground {
		Ground FLAT = (x, z) -> 0.0;

		double height(double x, double z);
	}

	/** 색과 불투명도 (0xAARRGGBB): 면, 테두리, 번지는 빛. */
	public record Colors(int fill, int line, int glow) {
		public Colors fade(float k) {
			return new Colors(scale(fill, k), scale(line, k), scale(glow, k));
		}

		private static int scale(int argb, float k) {
			return FxCanvas.argb(argb, (argb >>> 24) / 255f * k);
		}
	}

	/** 꼭짓점 네 개의 좌표(x, z)와 색 종류. */
	private record Quad(double[] x, double[] z, int[] role) {
	}

	private static final List<Quad> QUADS = build();

	private HorusMarkShape() {
	}

	/**
	 * @param center 문양 가운데 (카메라 기준 좌표)
	 * @param radius 바깥 고리의 반지름 (블록)
	 * @param yaw    문양의 앞 방향 (도). 양옆의 빛은 이 방향의 좌우로 뻗는다
	 */
	public static void draw(FxCanvas canvas, Vec3 center, double radius, double yaw, Ground ground, Colors colors) {
		if (radius <= 0.0) {
			return;
		}
		double cos = Math.cos(Math.toRadians(yaw)) * radius;
		double sin = Math.sin(Math.toRadians(yaw)) * radius;
		int[] argb = {colors.fill(), colors.line(), colors.glow(), colors.glow() & 0xFFFFFF};
		Vec3[] p = new Vec3[4];
		for (Quad quad : QUADS) {
			for (int i = 0; i < 4; i++) {
				double x = quad.x()[i] * cos - quad.z()[i] * sin;
				double z = quad.x()[i] * sin + quad.z()[i] * cos;
				p[i] = center.add(x, ground.height(x, z), z);
			}
			int[] role = quad.role();
			canvas.quad(p[0], p[1], p[2], p[3], argb[role[0]], argb[role[1]], argb[role[2]], argb[role[3]]);
		}
	}

	/** 범위 안쪽을 옅게 채우는 원. 가운데와 가장자리의 색이 다르다. */
	public static void disc(FxCanvas canvas, Vec3 center, double radius, Ground ground, int middle, int edge) {
		int rings = 6;
		int around = 48;
		for (int r = 0; r < rings; r++) {
			int c0 = mix(middle, edge, (double) r / rings);
			int c1 = mix(middle, edge, (double) (r + 1) / rings);
			for (int i = 0; i < around; i++) {
				canvas.quad(polar(center, radius * r / rings, i, around, ground), polar(center, radius * (r + 1) / rings, i, around, ground),
						polar(center, radius * (r + 1) / rings, i + 1, around, ground),
						polar(center, radius * r / rings, i + 1, around, ground), c0, c1, c1, c0);
			}
		}
	}

	private static Vec3 polar(Vec3 center, double radius, int i, int around, Ground ground) {
		double angle = Math.PI * 2.0 * i / around;
		double x = Math.cos(angle) * radius;
		double z = Math.sin(angle) * radius;
		return center.add(x, ground.height(x, z), z);
	}

	private static int mix(int a, int b, double k) {
		int out = 0;
		for (int shift = 0; shift < 32; shift += 8) {
			out |= (int) Math.round((a >>> shift & 0xFF) * (1.0 - k) + (b >>> shift & 0xFF) * k) << shift;
		}
		return out;
	}

	// ===================== 모양 만들기 =====================

	private static List<Quad> build() {
		List<Quad> quads = new ArrayList<>();
		ring(quads, INNER_IN, INNER_OUT, 48);
		ring(quads, MIDDLE_IN, MIDDLE_OUT, 64);
		for (int side = -1; side <= 1; side += 2) {
			arc(quads, side);
			spike(quads, side);
		}
		return List.copyOf(quads);
	}

	private static void ring(List<Quad> quads, double in, double out, int segments) {
		List<double[]> inner = new ArrayList<>();
		List<double[]> outer = new ArrayList<>();
		for (int i = 0; i < segments; i++) {
			double angle = Math.PI * 2.0 * i / segments;
			inner.add(new double[] {Math.cos(angle) * in, Math.sin(angle) * in});
			outer.add(new double[] {Math.cos(angle) * out, Math.sin(angle) * out});
		}
		for (int i = 0; i < segments; i++) {
			int j = (i + 1) % segments;
			fill(quads, inner.get(i), outer.get(i), outer.get(j), inner.get(j));
		}
		outline(quads, outer, false);
		outline(quads, inner, true);
	}

	/** 바깥 고리의 앞(side 1) 또는 뒤(-1) 절반과 양 끝의 꺾인 부분. */
	private static void arc(List<Quad> quads, int side) {
		int segments = 44;
		double inStart = Math.asin(GAP / OUTER_IN);
		double outStart = Math.asin(GAP);
		double[] before = null;
		double[] beforeOut = null;
		for (int i = 0; i <= segments; i++) {
			double k = (double) i / segments;
			double a = inStart + (Math.PI - 2.0 * inStart) * k;
			double b = outStart + (Math.PI - 2.0 * outStart) * k;
			double[] in = {Math.cos(a) * OUTER_IN, Math.sin(a) * OUTER_IN * side};
			double[] out = {Math.cos(b), Math.sin(b) * side};
			if (before != null) {
				fill(quads, before, beforeOut, out, in);
			}
			before = in;
			beforeOut = out;
		}
		double half = (ARM_TOP - GAP) / 2.0;
		double middle = (ARM_TOP + GAP) / 2.0;
		int strips = 6;
		for (int mirror = -1; mirror <= 1; mirror += 2) {
			for (int i = 0; i < strips; i++) {
				double z0 = GAP + (ARM_TOP - GAP) * i / strips;
				double z1 = GAP + (ARM_TOP - GAP) * (i + 1) / strips;
				fill(quads, new double[] {mirror * Math.sqrt(1.0 - z0 * z0), z0 * side},
						new double[] {mirror * (ARM_END + cap(z0 - middle, half)), z0 * side},
						new double[] {mirror * (ARM_END + cap(z1 - middle, half)), z1 * side},
						new double[] {mirror * Math.sqrt(1.0 - z1 * z1), z1 * side});
			}
		}

		List<double[]> contour = new ArrayList<>();
		double top = Math.asin(ARM_TOP);
		for (int i = 0; i <= segments; i++) {
			double a = top + (Math.PI - 2.0 * top) * i / segments;
			contour.add(new double[] {Math.cos(a), Math.sin(a) * side});
		}
		for (int i = 0; i <= 8; i++) { // 왼쪽 끝: 위에서 아래로
			double a = Math.PI / 2.0 + Math.PI * i / 8;
			contour.add(new double[] {-ARM_END + Math.cos(a) * half, (middle + Math.sin(a) * half) * side});
		}
		for (int i = 0; i <= segments; i++) {
			double a = Math.PI - inStart - (Math.PI - 2.0 * inStart) * i / segments;
			contour.add(new double[] {Math.cos(a) * OUTER_IN, Math.sin(a) * OUTER_IN * side});
		}
		for (int i = 0; i <= 8; i++) { // 오른쪽 끝: 아래에서 위로
			double a = -Math.PI / 2.0 + Math.PI * i / 8;
			contour.add(new double[] {ARM_END + Math.cos(a) * half, (middle + Math.sin(a) * half) * side});
		}
		outline(quads, contour, false);
	}

	private static double cap(double offset, double half) {
		return Math.sqrt(Math.max(0.0, half * half - offset * offset));
	}

	/** 양옆의 뾰족한 빛: 안쪽 끝은 날카롭고 바깥쪽으로 갈수록 두꺼워지다 둥글게 끝난다. */
	private static void spike(List<Quad> quads, int side) {
		int segments = 16;
		List<double[]> upper = new ArrayList<>();
		List<double[]> lower = new ArrayList<>();
		for (int i = 0; i <= segments; i++) {
			double k = (double) i / segments;
			double x = side * (SPIKE_START + (TIP - SPIKE_START) * k);
			double swell = Math.pow(Math.min(1.0, k / 0.55), 0.8);
			double round = k <= 0.8 ? 1.0 : Math.sqrt(Math.max(0.0, 1.0 - Math.pow((k - 0.8) / 0.2, 2.0)));
			upper.add(new double[] {x, SPIKE_HALF * swell * round});
			lower.add(new double[] {x, -SPIKE_HALF * swell * round});
		}
		for (int i = 0; i < segments; i++) {
			fill(quads, upper.get(i), lower.get(i), lower.get(i + 1), upper.get(i + 1));
		}
		List<double[]> contour = new ArrayList<>(upper);
		for (int i = segments - 1; i > 0; i--) {
			contour.add(lower.get(i));
		}
		outline(quads, contour, false);
	}

	private static void fill(List<Quad> quads, double[] a, double[] b, double[] c, double[] d) {
		quad(quads, a, b, c, d, FILL, FILL, FILL, FILL);
	}

	private static void quad(List<Quad> quads, double[] a, double[] b, double[] c, double[] d, int... roles) {
		quads.add(new Quad(new double[] {a[0], b[0], c[0], d[0]}, new double[] {a[1], b[1], c[1], d[1]}, roles));
	}

	/** 닫힌 윤곽선을 따라 테두리와, 바깥으로 번지는 빛. hole이면 안쪽으로 번진다 (고리의 안쪽 선). */
	private static void outline(List<Quad> quads, List<double[]> points, boolean hole) {
		List<double[]> loop = new ArrayList<>(); // 겹친 점은 방향을 정할 수 없으므로 뺀다
		for (double[] point : points) {
			if (loop.isEmpty() || distance(loop.getLast(), point) > 1.0E-6) {
				loop.add(point);
			}
		}
		if (distance(loop.getFirst(), loop.getLast()) <= 1.0E-6) {
			loop.removeLast();
		}
		int n = loop.size();
		double area = 0.0;
		for (int i = 0; i < n; i++) {
			double[] a = loop.get(i);
			double[] b = loop.get((i + 1) % n);
			area += a[0] * b[1] - b[0] * a[1];
		}
		double sign = (area > 0.0 ? 1.0 : -1.0) * (hole ? -1.0 : 1.0);
		double[][] normal = new double[n][];
		for (int i = 0; i < n; i++) {
			double[] a = direction(loop.get((i + n - 1) % n), loop.get(i));
			double[] b = direction(loop.get(i), loop.get((i + 1) % n));
			double tx = a[0] + b[0];
			double tz = a[1] + b[1];
			double length = Math.hypot(tx, tz);
			if (length < 0.2) { // 뾰족한 끝: 나아가던 방향으로
				normal[i] = a;
			} else {
				normal[i] = new double[] {tz / length * sign, -tx / length * sign};
			}
		}
		for (int i = 0; i < n; i++) {
			int j = (i + 1) % n;
			double[] a = loop.get(i);
			double[] b = loop.get(j);
			double[] a0 = along(a, normal[i], -LINE_HALF);
			double[] a1 = along(a, normal[i], LINE_HALF);
			double[] a2 = along(a, normal[i], GLOW);
			double[] b0 = along(b, normal[j], -LINE_HALF);
			double[] b1 = along(b, normal[j], LINE_HALF);
			double[] b2 = along(b, normal[j], GLOW);
			quad(quads, a0, a1, b1, b0, LINE, LINE, LINE, LINE);
			quad(quads, a1, a2, b2, b1, HALO, CLEAR, CLEAR, HALO);
		}
	}

	private static double distance(double[] a, double[] b) {
		return Math.hypot(a[0] - b[0], a[1] - b[1]);
	}

	private static double[] direction(double[] a, double[] b) {
		double length = Math.max(1.0E-9, distance(a, b));
		return new double[] {(b[0] - a[0]) / length, (b[1] - a[1]) / length};
	}

	private static double[] along(double[] p, double[] normal, double distance) {
		return new double[] {p[0] + normal[0] * distance, p[1] + normal[1] * distance};
	}
}

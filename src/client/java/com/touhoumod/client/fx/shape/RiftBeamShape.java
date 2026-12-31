package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.skill.tenshi.RiftBeam;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;

/**
 * 균열에서 뿜어져 나오는 검기 모양 빔 ({@link RiftBeam}). 단면을 칸으로 나누고 칸마다 막힌 거리까지만 그린다. 옆 칸과 끝나는 거리가
 * 다르면 그 사이에 드러난 면도 막아서, 벽이나 방패에 일부가 가려져도 속이 비어 보이지 않는다.
 * 가운데는 하얗고 위아래 가장자리로 갈수록 노랑, 주황, 빨강으로 일렁인다.
 */
public final class RiftBeamShape {
	/** 단면을 나누는 칸 수 (좌우, 위아래). */
	public static final int ACROSS = 8;
	public static final int DOWN = 64;
	/** 빔 방향으로 나누는 수. */
	private static final int ALONG = 30;
	private static final int[] COLORS = {0xFFFFFF, 0xFFFDE8, 0xFFE27A, 0xFFB02E, 0xF4631E, 0xC81E1E};
	private static final double[] STOPS = {0.0, 0.42, 0.6, 0.74, 0.88, 1.05};
	private static final int FLAMES = 44;
	private static final int STREAKS = 40;

	private final RiftBeam beam;
	/** 카메라 기준으로 옮긴 가운데, 빔의 세 방향. */
	private final Vec3 center;
	private final Vec3 axis;
	private final Vec3 up;
	private final Vec3 right;
	private final double[] stops = new double[ALONG + 1];
	private final double[][] reach;
	private final double thickness;
	private final double seconds;

	/**
	 * @param camera    카메라 위치 (월드)
	 * @param reach     칸마다 빔이 끝나는 거리 [좌우][위아래]
	 * @param thickness 굵기 비율 (0~1, 사라질 때 줄어든다)
	 * @param seconds   발사한 뒤 지난 시간
	 */
	public RiftBeamShape(RiftBeam beam, Vec3 camera, double[][] reach, double thickness, double seconds) {
		this.beam = beam;
		this.center = beam.center().subtract(camera);
		this.axis = beam.axis();
		this.up = beam.up();
		this.right = beam.right();
		this.reach = reach;
		this.thickness = thickness;
		this.seconds = seconds;
		for (int i = 0; i <= ALONG; i++) {
			stops[i] = beam.length() * Math.pow((double) i / ALONG, 1.4);
		}
	}

	/** 칸 가운데의 좌우 / 위아래 비율 (-1~1). */
	public static double middle(int index, int count) {
		return -1.0 + 2.0 * (index + 0.5) / count;
	}

	private static double edge(int index, int count) {
		return -1.0 + 2.0 * index / count;
	}

	/** 줄기 위의 점. 균열 테두리가 보이게 균열 안쪽에서는 조금 가늘게 시작한다. */
	private Vec3 at(double u, double v, double s, double scale) {
		double k = thickness * scale * Math.min(1.0, 0.72 + 0.28 * s / 1.5);
		return center.add(axis.scale(s)).add(right.scale(u * RiftBeam.profile(v) * beam.widthAt(s) / 2.0 * k))
				.add(up.scale(v * beam.heightAt(s) / 2.0 * k));
	}

	/** 일렁이는 색: 가운데(0) 하양 → 가장자리(1) 빨강. */
	private int color(double v, double s, float alpha) {
		double wave = 0.10 * Math.sin(s * 0.9 - seconds * 34.0 + v * 4.0) + 0.06 * Math.sin(s * 2.3 - seconds * 61.0 - v * 9.0)
				+ 0.05 * Math.sin(s * 0.35 - seconds * 21.0 + (v > 0 ? 2.0 : 0.0));
		double e = Math.abs(v) + wave * (0.35 + 0.65 * Math.abs(v));
		for (int i = 1; i < STOPS.length; i++) {
			if (e < STOPS[i]) {
				return FxCanvas.argb(ARGB.linearLerp((float) Math.max(0.0, (e - STOPS[i - 1]) / (STOPS[i] - STOPS[i - 1])),
						COLORS[i - 1], COLORS[i]), alpha);
			}
		}
		return FxCanvas.argb(COLORS[COLORS.length - 1], alpha);
	}

	private record Quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ca, int cb, int cc, int cd, double distance) {
	}

	/** 몸체 ({@link com.touhoumod.client.render.FxLayer#SOLID}). SOLID는 깊이를 기록하지 않으므로 먼 면부터 그려 가까운 면으로 덮는다. */
	public void body(FxCanvas canvas, float alpha) {
		List<Quad> quads = new ArrayList<>();
		for (int j = 0; j < DOWN; j++) {
			double v0 = edge(j, DOWN);
			double v1 = edge(j + 1, DOWN);
			side(quads, -1.0, v0, -1.0, v1, 0.0, reach[0][j], alpha);
			side(quads, 1.0, v0, 1.0, v1, 0.0, reach[ACROSS - 1][j], alpha);
			for (int i = 0; i < ACROSS; i++) {
				double u0 = edge(i, ACROSS);
				double u1 = edge(i + 1, ACROSS);
				double r = reach[i][j];
				if (r > 0.0) {
					add(quads, at(u0, v0, r, 1.0), at(u1, v0, r, 1.0), at(u1, v1, r, 1.0), at(u0, v1, r, 1.0),
							color(v0, r, alpha), color(v0, r, alpha), color(v1, r, alpha), color(v1, r, alpha));
				}
				if (i + 1 < ACROSS) {
					side(quads, u1, v0, u1, v1, Math.min(r, reach[i + 1][j]), Math.max(r, reach[i + 1][j]), alpha);
				}
				if (j + 1 < DOWN) {
					side(quads, u0, v1, u1, v1, Math.min(r, reach[i][j + 1]), Math.max(r, reach[i][j + 1]), alpha);
				}
			}
		}
		quads.sort(Comparator.comparingDouble(Quad::distance).reversed());
		for (Quad q : quads) {
			canvas.quad(q.a, q.b, q.c, q.d, q.ca, q.cb, q.cc, q.cd);
		}
	}

	/** 두 줄기 사이의 면을 from부터 to까지. */
	private void side(List<Quad> quads, double u0, double v0, double u1, double v1, double from, double to, float alpha) {
		if (to - from < 0.01) {
			return;
		}
		double s = from;
		for (int k = 1; k <= ALONG && s < to; k++) {
			if (stops[k] <= s) {
				continue;
			}
			double next = Math.min(to, stops[k]);
			add(quads, at(u0, v0, s, 1.0), at(u1, v1, s, 1.0), at(u1, v1, next, 1.0), at(u0, v0, next, 1.0),
					color(v0, s, alpha), color(v1, s, alpha), color(v1, next, alpha), color(v0, next, alpha));
			s = next;
		}
	}

	private static void add(List<Quad> quads, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ca, int cb, int cc, int cd) {
		quads.add(new Quad(a, b, c, d, ca, cb, cc, cd, a.add(b).add(c).add(d).lengthSqr()));
	}

	/** 둘레의 불빛, 가장자리에서 날리는 불꽃, 빠르게 흐르는 빛줄기 ({@link com.touhoumod.client.render.FxLayer#GLOW}). */
	public void glow(FxCanvas canvas, float alpha) {
		for (int layer = 0; layer < 2; layer++) {
			double scale = layer == 0 ? 1.12 : 1.28;
			float strength = alpha * (layer == 0 ? 0.30f : 0.14f);
			for (int j = 0; j < DOWN; j += 2) {
				double v0 = edge(j, DOWN);
				double v1 = edge(j + 2, DOWN);
				for (int sign = -1; sign <= 1; sign += 2) {
					double limit = Math.min(reach[sign < 0 ? 0 : ACROSS - 1][j], reach[sign < 0 ? 0 : ACROSS - 1][j + 1]);
					for (int k = 0; k < ALONG && stops[k] < limit; k++) {
						double s0 = stops[k];
						double s1 = Math.min(limit, stops[k + 1]);
						int c0 = halo(v0, strength);
						int c1 = halo(v1, strength);
						canvas.quad(at(sign, v0, s0, scale), at(sign, v1, s0, scale), at(sign, v1, s1, scale),
								at(sign, v0, s1, scale), c0, c1, c1, c0);
					}
				}
			}
		}
		for (int i = 0; i < FLAMES; i++) {
			int sign = i % 2 == 0 ? 1 : -1;
			double s = wrap(random(i) + seconds * 1.3) * beam.length();
			if (reach[ACROSS / 2][sign > 0 ? DOWN - 1 : 0] < s) {
				continue;
			}
			double size = 0.35 + 0.045 * s;
			Vec3 root = at(0.0, sign * 0.94, s, 1.0);
			Vec3 tip = root.add(up.scale(sign * size * (0.8 + random(i + 50)))).add(axis.scale(size * 2.2));
			Vec3 back = axis.scale(size * 0.9);
			canvas.quad(root.subtract(back), root.add(back), tip, tip, FxCanvas.argb(0xF0501A, alpha * 0.85f),
					FxCanvas.argb(0xFFB02E, alpha * 0.85f), FxCanvas.argb(0xE02A1A, 0f), FxCanvas.argb(0xE02A1A, 0f));
		}
		for (int i = 0; i < STREAKS; i++) {
			double u = i % 2 == 0 ? 1.0 : -1.0;
			double v = (random(i + 100) - 0.5) * 1.5;
			double s = wrap(random(i + 200) + seconds * 2.4) * beam.length();
			int cell = Math.clamp((int) ((v + 1.0) / 2.0 * DOWN), 0, DOWN - 1);
			double end = Math.min(s + 3.0 + s * 0.08, reach[u < 0 ? 0 : ACROSS - 1][cell]);
			if (end > s) {
				EnergyBoltShape.streak(canvas, at(u, v, s, 1.04), at(u, v, end, 1.04), 0.03 + 0.0015 * s,
						FxCanvas.argb(Math.abs(v) < 0.45 ? 0xFFD060 : 0xFFF6D0, alpha * 0.8f));
			}
		}
	}

	/** 둘레 불빛은 위아래 가장자리에만 있다: 가운데까지 덮으면 하얀 속이 주황으로 물든다. */
	private static int halo(double v, float strength) {
		double k = Math.clamp((Math.abs(v) - 0.45) / 0.45, 0.0, 1.0);
		return FxCanvas.argb(0xFF7A22, strength * (float) k);
	}

	private static double wrap(double value) {
		return value - Math.floor(value);
	}

	private static double random(int index) {
		return wrap(Math.sin(index * 78.233 + 12.9898) * 43758.5453);
	}
}

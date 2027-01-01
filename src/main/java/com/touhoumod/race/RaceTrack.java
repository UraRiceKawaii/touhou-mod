package com.touhoumod.race;

import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * 레이싱 트랙의 모양: 길 가운데 선, 높이, 체크포인트. 맵 짓기({@code map.RaceMap}), 서버의 순위와 체크포인트({@link Race}),
 * 클라이언트의 벽({@code client.race.RaceClient})이 모두 이것을 쓰므로 서로 어긋나지 않는다.
 *
 * <p>좌표는 트랙 좌표다: x는 동쪽, z는 남쪽, 정수 좌표 = 블록의 한가운데. 높이 0 = 가장 낮은 길바닥의 윗면.
 * {@code s}는 출발선에서 길을 따라 나아간 거리(0 ~ {@link #length()})이다. 다리 위와 아래는 x, z가 같아도 s가 전혀 다르므로,
 * 위치는 항상 <b>직전의 s 근처에서만</b> 찾아({@link #project}) 둘을 구분한다.
 */
public final class RaceTrack {
	/** 길 너비의 절반 (블록). */
	public static final double HALF_WIDTH = 4.5;
	/** 휠체어 가운데가 갈 수 있는 가장 먼 옆 거리: 휠체어가 벽 바로 앞에서 미끄러진다. */
	public static final double DRIVE_LIMIT = HALF_WIDTH - 0.65;

	/** 꺾이는 점 {x, z, 둥글게 도는 반지름}, 달리는 순서대로. */
	private static final double[][] CORNERS = {
			{80, 60, 8}, {80, 45, 6}, {67, 45, 5}, {67, 32, 5}, {83, 32, 6}, {83, 8, 8}, {62, 8, 5}, {62, 21, 5},
			{50, 21, 5}, {50, 8, 5}, {36, 8, 6}, {36, 24, 6}, {22, 24, 5}, {22, 9, 5}, {8, 9, 6}, {8, 37, 7},
			{45, 37, 7}, {45, 74, 7}, {7, 74, 7}, {7, 60, 7}};
	/** 높이가 바뀌는 점 {x, z, 높이}, 출발선부터 순서대로. 사이는 일정하게 이어진다. */
	private static final double[][] HEIGHTS = {
			{80, 54, 0}, {83, 18, 4}, {14, 37, 4}, {45, 46, 8}, {45, 68, 8}, {7, 67, 0}};
	/** 체크포인트 {x, z}. 첫 번째가 출발선이다. */
	private static final double[][] CHECKPOINTS = {
			{18, 60}, {50, 60}, {80, 54}, {71, 32}, {80, 10}, {56, 21}, {36, 14}, {22, 12}, {8, 30}, {36, 37},
			{45, 63}, {20, 74}};
	private static final double STEP = 0.1;

	private static final RaceTrack INSTANCE = new RaceTrack();

	/** 길 위의 한 점: 나아간 거리 s, 가운데에서 옆으로 떨어진 거리 (+면 달리는 방향의 오른쪽). */
	public record Spot(double s, double side) {
	}

	/** 꺾이는 곳: 커브가 시작되는 점, 들어가는 방향, 나오는 방향, 반지름. */
	public record Curve(double x, double z, double inX, double inZ, double outX, double outZ, double radius) {
	}

	private final double[] xs;
	private final double[] zs;
	private final double[] dirX;
	private final double[] dirZ;
	private final double length;
	private final double[] heightAt;
	private final double[] checkpointAt;
	private final List<Curve> curves = new ArrayList<>();

	public static RaceTrack get() {
		return INSTANCE;
	}

	private RaceTrack() {
		// 직선과 원호를 잇는 점들
		List<double[]> outline = new ArrayList<>();
		int n = CORNERS.length;
		for (int i = 0; i < n; i++) {
			double[] before = CORNERS[(i + n - 1) % n];
			double[] corner = CORNERS[i];
			double[] after = CORNERS[(i + 1) % n];
			double in = Math.hypot(corner[0] - before[0], corner[1] - before[1]);
			double out = Math.hypot(after[0] - corner[0], after[1] - corner[1]);
			double ux = (corner[0] - before[0]) / in;
			double uz = (corner[1] - before[1]) / in;
			double vx = (after[0] - corner[0]) / out;
			double vz = (after[1] - corner[1]) / out;
			double r = corner[2];
			curves.add(new Curve(corner[0] - ux * r, corner[1] - uz * r, ux, uz, vx, vz, r));
			double cx = corner[0] - ux * r + vx * r;
			double cz = corner[1] - uz * r + vz * r;
			for (int k = 0; k <= 90; k++) {
				double a = Math.toRadians(k);
				outline.add(new double[]{cx - vx * r * Math.cos(a) + ux * r * Math.sin(a),
						cz - vz * r * Math.cos(a) + uz * r * Math.sin(a)});
			}
		}
		// 출발선에서 시작하게 돌려 놓는다 (출발선은 마지막 점과 첫 점 사이 직선 위에 있다)
		outline.add(0, CHECKPOINTS[0].clone());
		outline.add(CHECKPOINTS[0].clone());
		double total = 0.0;
		double[] at = new double[outline.size()];
		for (int i = 1; i < at.length; i++) {
			total += Math.hypot(outline.get(i)[0] - outline.get(i - 1)[0], outline.get(i)[1] - outline.get(i - 1)[1]);
			at[i] = total;
		}
		length = total;
		// 같은 간격으로 다시 나눈다
		int count = (int) Math.round(total / STEP);
		xs = new double[count];
		zs = new double[count];
		dirX = new double[count];
		dirZ = new double[count];
		int segment = 0;
		for (int i = 0; i < count; i++) {
			double s = total * i / count;
			while (at[segment + 1] < s) {
				segment++;
			}
			double part = at[segment + 1] - at[segment];
			double k = part <= 0.0 ? 0.0 : (s - at[segment]) / part;
			xs[i] = Mth.lerp(k, outline.get(segment)[0], outline.get(segment + 1)[0]);
			zs[i] = Mth.lerp(k, outline.get(segment)[1], outline.get(segment + 1)[1]);
		}
		for (int i = 0; i < count; i++) {
			int a = (i + count - 1) % count;
			int b = (i + 1) % count;
			double l = Math.hypot(xs[b] - xs[a], zs[b] - zs[a]);
			dirX[i] = (xs[b] - xs[a]) / l;
			dirZ[i] = (zs[b] - zs[a]) / l;
		}
		heightAt = new double[HEIGHTS.length];
		for (int i = 0; i < HEIGHTS.length; i++) {
			heightAt[i] = nearest(HEIGHTS[i][0], HEIGHTS[i][1]);
		}
		checkpointAt = new double[CHECKPOINTS.length];
		for (int i = 1; i < CHECKPOINTS.length; i++) {
			checkpointAt[i] = nearest(CHECKPOINTS[i][0], CHECKPOINTS[i][1]);
		}
	}

	private double nearest(double x, double z) {
		int best = 0;
		for (int i = 1; i < xs.length; i++) {
			if (Mth.square(xs[i] - x) + Mth.square(zs[i] - z) < Mth.square(xs[best] - x) + Mth.square(zs[best] - z)) {
				best = i;
			}
		}
		return best * length / xs.length;
	}

	/** 한 바퀴 길이 (블록). */
	public double length() {
		return length;
	}

	public List<Curve> curves() {
		return curves;
	}

	public int checkpoints() {
		return checkpointAt.length;
	}

	/** 출발선을 처음 지난 곳부터 세어 index번째 체크포인트까지 나아간 거리 (한 바퀴를 넘으면 계속 늘어난다). */
	public double checkpointDistance(int index) {
		return (index / checkpointAt.length) * length + checkpointAt[index % checkpointAt.length];
	}

	/** s를 0 ~ length로. */
	public double wrap(double s) {
		double w = s % length;
		return w < 0.0 ? w + length : w;
	}

	/** from에서 to까지 가까운 쪽으로 간 거리 (뒤로 가면 음수). */
	public double delta(double from, double to) {
		double d = wrap(to - from);
		return d > length / 2.0 ? d - length : d;
	}

	/** 길 가운데 선을 잇는 점의 수, i번째 점. */
	public int samples() {
		return xs.length;
	}

	public double sampleS(int i) {
		return i * length / xs.length;
	}

	public double sampleX(int i) {
		return xs[i];
	}

	public double sampleZ(int i) {
		return zs[i];
	}

	private int index(double s) {
		return (int) Math.round(wrap(s) / length * xs.length) % xs.length;
	}

	/** s에서 옆으로 side만큼 떨어진 곳의 x, z. */
	public double x(double s, double side) {
		int i = index(s);
		double rest = delta(sampleS(i), s);
		return xs[i] + dirX[i] * rest - dirZ[i] * side;
	}

	public double z(double s, double side) {
		int i = index(s);
		double rest = delta(sampleS(i), s);
		return zs[i] + dirZ[i] * rest + dirX[i] * side;
	}

	/** s에서 달리는 방향 (마인크래프트 yaw, 도). */
	public float yaw(double s) {
		int i = index(s);
		return (float) (Mth.atan2(-dirX[i], dirZ[i]) * Mth.RAD_TO_DEG);
	}

	/** s에서의 길 높이 (블록). */
	public double height(double s) {
		double w = wrap(s);
		if (w <= heightAt[0] || w >= heightAt[heightAt.length - 1]) {
			return 0.0;
		}
		for (int i = 1; i < heightAt.length; i++) {
			if (w <= heightAt[i]) {
				return Mth.lerp((w - heightAt[i - 1]) / (heightAt[i] - heightAt[i - 1]), HEIGHTS[i - 1][2], HEIGHTS[i][2]);
			}
		}
		return 0.0;
	}

	/** 실제로 놓인 길바닥의 높이: 반 블록 단위. */
	public double surface(double s) {
		return Math.round(height(s) * 2.0) / 2.0;
	}

	/** (x, z)에 가장 가까운 길을 around에서 앞뒤로 window 안에서만 찾는다 (다리 위아래가 섞이지 않게). */
	public Spot project(double x, double z, double around, double window) {
		int center = index(around);
		int reach = Math.min(xs.length / 2, (int) Math.ceil(window / length * xs.length));
		int best = center;
		double bestDistance = Double.MAX_VALUE;
		for (int k = -reach; k <= reach; k++) {
			int i = Math.floorMod(center + k, xs.length);
			double d = Mth.square(xs[i] - x) + Mth.square(zs[i] - z);
			if (d < bestDistance) {
				bestDistance = d;
				best = i;
			}
		}
		return spot(best, x, z);
	}

	/** 직전 위치를 모를 때: 높이까지 보고 가장 가까운 길을 찾는다 (y = 가장 낮은 길바닥에서 잰 발 높이). */
	public Spot locate(double x, double y, double z) {
		int best = 0;
		double bestDistance = Double.MAX_VALUE;
		for (int i = 0; i < xs.length; i++) {
			double d = Mth.square(xs[i] - x) + Mth.square(zs[i] - z) + Mth.square(2.0 * (height(sampleS(i)) - y));
			if (d < bestDistance) {
				bestDistance = d;
				best = i;
			}
		}
		return spot(best, x, z);
	}

	private Spot spot(int i, double x, double z) {
		double dx = x - xs[i];
		double dz = z - zs[i];
		double along = Mth.clamp(dx * dirX[i] + dz * dirZ[i], -STEP, STEP);
		double side = dz * dirX[i] - dx * dirZ[i];
		return new Spot(wrap(sampleS(i) + along), side);
	}
}

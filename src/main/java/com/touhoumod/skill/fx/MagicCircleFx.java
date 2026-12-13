package com.touhoumod.skill.fx;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 파티클로 그리는 원형 마법진. 정해진 방향을 정면으로 마주 보게 세워진다.
 *
 * <p>무늬 (바깥에서 안쪽 순):
 * <ul>
 *   <li>바깥 원 테두리 두 겹</li>
 *   <li>두 테두리 사이에 같은 간격으로 놓인 짧은 눈금 (룬 자리)</li>
 *   <li>안쪽 테두리에 꼭짓점이 닿는 오각별</li>
 *   <li>가운데 작은 원</li>
 * </ul>
 * 각 무늬는 점마다 "드러나는 시점(0~1)"이 정해져 있어, 시전 진행도에 맞춰 바깥 테두리부터 시계 방향으로
 * 그려지고 별과 안쪽 원이 이어서 완성된다. 새로 드러난 점만 보내고, 점 수명을 남은 시전 시간으로 주므로
 * 같은 점을 다시 보낼 필요가 없다 (파티클 수 절약).
 */
public final class MagicCircleFx {
	/**
	 * 마법진 설정.
	 *
	 * @param radius     바깥 테두리 반경 (블록). 지름 8이면 4
	 * @param spacing    선을 이루는 점 간격 (블록). 작을수록 촘촘하고 파티클이 늘어난다
	 * @param ringColor  바깥 테두리와 눈금 색 (0xRRGGBB)
	 * @param starColor  오각별 색
	 * @param innerColor 가운데 작은 원 색
	 */
	public record Settings(double radius, double spacing, int ringColor, int starColor, int innerColor) {
	}

	/** 마법진 위의 점 하나. u = 오른쪽, v = 위쪽 (블록), reveal = 드러나는 시점 (0~1). */
	private record Point(double u, double v, double reveal, int color) {
	}

	private final Settings settings;
	private final List<Point> points;

	public MagicCircleFx(Settings settings) {
		this.settings = settings;
		this.points = buildPoints();
	}

	/** 마법진 하나를 완성하는 데 보내는 파티클 수. */
	public int particleCount() {
		return points.size();
	}

	private List<Point> buildPoints() {
		List<Point> list = new ArrayList<>();
		double r = settings.radius();
		// 무늬별 그려지는 구간 (시작, 끝). 겹치게 둬서 여러 무늬가 동시에 자라난다.
		ring(list, r, 0.00, 0.55, settings.ringColor());
		ring(list, r * 0.88, 0.05, 0.60, settings.ringColor());
		ticks(list, r * 0.90, r * 0.98, 24, 0.20, 0.70, settings.ringColor());
		star(list, r * 0.88, 0.40, 0.90, settings.starColor());
		ring(list, r * 0.30, 0.65, 1.00, settings.innerColor());
		return List.copyOf(list);
	}

	/** 맨 위에서 시작해 시계 방향(마법진을 뒤에서 보는 시전자 기준)으로 그려지는 원. */
	private void ring(List<Point> list, double radius, double start, double end, int color) {
		int count = Math.max(12, (int) Math.ceil(2.0 * Math.PI * radius / settings.spacing()));
		for (int i = 0; i < count; i++) {
			double f = (double) i / count;
			double angle = 2.0 * Math.PI * f;
			list.add(new Point(Math.sin(angle) * radius, Math.cos(angle) * radius, start + (end - start) * f, color));
		}
	}

	/** 두 반경 사이의 짧은 방사형 눈금. 시계 방향으로 하나씩 나타난다. */
	private void ticks(List<Point> list, double inner, double outer, int count, double start, double end, int color) {
		int steps = Math.max(1, (int) Math.round((outer - inner) / settings.spacing()));
		for (int i = 0; i < count; i++) {
			double f = (double) i / count;
			double angle = 2.0 * Math.PI * (i + 0.5) / count;
			for (int k = 0; k <= steps; k++) {
				double rr = inner + (outer - inner) * k / steps;
				list.add(new Point(Math.sin(angle) * rr, Math.cos(angle) * rr, start + (end - start) * f, color));
			}
		}
	}

	/** 꼭짓점이 반경 radius 원에 닿는 오각별. 한 붓 그리기 순서로 이어서 그려진다. */
	private void star(List<Point> list, double radius, double start, double end, int color) {
		double[][] vertex = new double[5][];
		for (int i = 0; i < 5; i++) {
			double angle = 2.0 * Math.PI * i / 5.0;
			vertex[i] = new double[]{Math.sin(angle) * radius, Math.cos(angle) * radius};
		}
		int[] order = {0, 2, 4, 1, 3, 0};
		double edge = Math.hypot(vertex[2][0] - vertex[0][0], vertex[2][1] - vertex[0][1]);
		int perEdge = Math.max(2, (int) Math.ceil(edge / settings.spacing()));
		int total = perEdge * 5;
		for (int e = 0; e < 5; e++) {
			double[] a = vertex[order[e]];
			double[] b = vertex[order[e + 1]];
			for (int k = 0; k < perEdge; k++) {
				double t = (double) k / perEdge;
				double f = (double) (e * perEdge + k) / total;
				list.add(new Point(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, start + (end - start) * f, color));
			}
		}
	}

	/**
	 * 드러나는 시점이 (fromT, toT] 사이인 점만 그린다.
	 *
	 * @param center   마법진 중심
	 * @param facing   마법진이 마주 보는 방향 (단위 벡터). 마법진 면은 이 방향에 수직이다
	 * @param fromT    이 진행도보다 뒤에 드러나는 점부터 (처음부터 그리려면 음수)
	 * @param toT      이 진행도까지 드러난 점만 (전체 = 1.0)
	 * @param duration 점 수명 (틱)
	 */
	public void draw(ServerLevel level, Vec3 center, Vec3 facing, double fromT, double toT, int duration) {
		Vec3[] basis = FxShapes.perpendicularBasis(facing);
		for (Point p : points) {
			if (p.reveal() <= fromT || p.reveal() > toT + 1.0E-6) {
				continue;
			}
			Vec3 pos = center.add(basis[0].scale(p.u())).add(basis[1].scale(p.v()));
			FxShapes.glow(level, pos, pos, p.color(), duration, true);
		}
	}
}

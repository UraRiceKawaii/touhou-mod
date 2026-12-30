package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.skill.fx.DevilScope;
import net.minecraft.world.phys.Vec3;

/**
 * 악마 조준경 문양 ({@link DevilScope}): 십자선이 있는 저격총 조준경, 양쪽의 박쥐 날개, 위의 뿔 두 개.
 * 아래 좌표는 모두 조준경 원 반경을 1로 본 값이다 (x 바깥쪽, y 위). 뒤에서 앞 순서로 겹쳐 그린다
 * ({@link com.touhoumod.client.render.FxLayer#GLOW}로 그릴 것).
 */
public final class DevilScopeShape {
	private static final int CIRCLE_SEGMENTS = 64;
	private static final int CURVE_SEGMENTS = 10;

	// ----- 날개 (한쪽) -----
	private static final double[] WING_ROOT = {0.95, 0.30};
	private static final double[] WING_ROOT_LOW = {0.92, -0.35};
	/** 날개 손목: 여기서 뼈대가 갈라진다. */
	private static final double[] WING_WRIST = {1.70, 1.10};
	/** 뼈대 끝 (위에서 아래로). */
	private static final double[][] WING_TIPS = {{3.05, 1.20}, {2.85, 0.20}, {2.25, -0.50}, {1.50, -0.80}};
	/** 뼈대 사이 막이 손목 쪽으로 파인 정도 (0 = 직선). */
	private static final double SCALLOP = 0.38;
	/** 날개 끝이 뒤로 젖혀지는 정도 (바깥으로 1 갈 때마다). */
	private static final double WING_SWEEP = 0.22;
	/** 펄럭일 때 위아래로 도는 각도 (라디안), 앞뒤로 더 젖혀지는 정도. */
	private static final double FLAP_ANGLE = 0.5;
	private static final double FLAP_SWEEP = 0.2;

	// ----- 뿔 (한쪽): 밑동, 휘는 점, 끝 -----
	private static final double[] HORN_BASE = {0.45, 0.86};
	private static final double[] HORN_BEND = {1.05, 1.30};
	private static final double[] HORN_TIP = {0.62, 1.95};
	private static final double HORN_WIDTH = 0.17;

	private DevilScopeShape() {
	}

	/** 문양이 놓이는 평면. flap = 날개 위치 (+1 = 위로 든 끝, -1 = 아래로 내린 끝, 0 = 평소). */
	private record Plane(FxCanvas canvas, Vec3 center, Vec3 axis, Vec3 right, Vec3 up, double radius, double flap) {
		/** side = 오른쪽 +1, 왼쪽 -1. */
		Vec3 at(double side, double x, double y) {
			return center.add(right.scale(side * x * radius)).add(up.scale(y * radius));
		}

		Vec3 wing(double side, double[] p) {
			double out = p[0] - WING_ROOT[0];
			double rise = p[1] - WING_ROOT[1];
			// 뿌리는 조준경에 붙어 있고, 바깥쪽일수록 뿌리를 축으로 크게 돈다
			double angle = flap * FLAP_ANGLE * Math.clamp(out / 0.75, 0.0, 1.0);
			double x = out * Math.cos(angle) - rise * Math.sin(angle);
			double y = out * Math.sin(angle) + rise * Math.cos(angle);
			return at(side, WING_ROOT[0] + x, WING_ROOT[1] + y)
					.subtract(axis.scale(out * (WING_SWEEP + flap * FLAP_SWEEP) * radius));
		}
	}

	/**
	 * @param center 조준경 가운데 (카메라 기준 좌표)
	 * @param axis   문양이 바라보는 방향 (단위 벡터)
	 * @param radius 조준경 원 반경 (블록)
	 * @param flap   날개 위치 (+1 = 위로 든 끝, -1 = 아래로 내린 끝, 0 = 평소)
	 * @param alpha  불투명도 (0~1)
	 */
	public static void draw(FxCanvas canvas, Vec3 center, Vec3 axis, DevilScope scope, double radius, double flap,
			float alpha) {
		if (radius <= 0.0 || alpha <= 0f) {
			return;
		}
		// 뿔이 항상 위를 향하게 세운다 (바로 위나 아래로 쏘면 북쪽이 위)
		Vec3 right = axis.cross(new Vec3(0.0, 1.0, 0.0));
		right = right.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
		Vec3 up = right.cross(axis).normalize();
		Plane plane = new Plane(canvas, center, axis, right, up, radius, flap);
		for (double side : new double[] {-1.0, 1.0}) {
			wing(plane, side, scope, alpha);
			horn(plane, side, 1.35, scope.lineColor(), scope.lineColor(), alpha); // 빛나는 테두리
			horn(plane, side, 1.0, scope.darkColor(), scope.wingColor(), alpha);
		}
		scope(plane, scope, alpha);
	}

	// ---------- 조준경 ----------

	private static void scope(Plane p, DevilScope scope, float alpha) {
		int line = scope.lineColor();
		ring(p, 1.0, 1.22, FxCanvas.argb(line, alpha * 0.6f), FxCanvas.argb(line, 0f)); // 둘레로 번지는 빛
		ring(p, 0.0, 0.88, FxCanvas.argb(line, alpha * 0.05f), FxCanvas.argb(line, alpha * 0.25f)); // 렌즈
		int dark = FxCanvas.argb(scope.darkColor(), alpha);
		int bright = FxCanvas.argb(line, alpha);
		ring(p, 0.88, 1.0, dark, dark);
		ring(p, 0.86, 0.89, bright, bright);
		ring(p, 0.99, 1.02, bright, bright);
		for (int i = 0; i < 4; i++) {
			double a = Math.PI / 2.0 * i;
			double dx = Math.cos(a);
			double dy = Math.sin(a);
			bar(p, dx, dy, 0.42, 0.88, 0.045, bright); // 바깥쪽 굵은 선
			bar(p, dx, dy, 0.42, 0.88, 0.028, dark);
			bar(p, dx, dy, 0.07, 0.42, 0.010, bright); // 안쪽 가는 선
			for (double d : new double[] {0.17, 0.25, 0.33}) { // 거리 눈금
				bar(p, dx, dy, d - 0.008, d + 0.008, 0.035, bright);
			}
		}
		ring(p, 0.0, 0.025, bright, bright); // 가운데 점
	}

	private static void ring(Plane p, double inner, double outer, int innerColor, int outerColor) {
		for (int i = 0; i < CIRCLE_SEGMENTS; i++) {
			double a = Math.PI * 2.0 * i / CIRCLE_SEGMENTS;
			double b = Math.PI * 2.0 * (i + 1) / CIRCLE_SEGMENTS;
			p.canvas().quad(p.at(1, Math.cos(a) * inner, Math.sin(a) * inner),
					p.at(1, Math.cos(a) * outer, Math.sin(a) * outer),
					p.at(1, Math.cos(b) * outer, Math.sin(b) * outer),
					p.at(1, Math.cos(b) * inner, Math.sin(b) * inner), innerColor, outerColor, outerColor, innerColor);
		}
	}

	/** 가운데에서 (dx, dy) 방향으로 from~to까지의 곧은 막대. */
	private static void bar(Plane p, double dx, double dy, double from, double to, double half, int color) {
		double nx = -dy * half;
		double ny = dx * half;
		p.canvas().quad(p.at(1, dx * from + nx, dy * from + ny), p.at(1, dx * to + nx, dy * to + ny),
				p.at(1, dx * to - nx, dy * to - ny), p.at(1, dx * from - nx, dy * from - ny), color);
	}

	// ---------- 날개 ----------

	private static void wing(Plane p, double side, DevilScope scope, float alpha) {
		int inner = FxCanvas.argb(scope.darkColor(), alpha * 0.9f);
		int outer = FxCanvas.argb(scope.wingColor(), alpha * 0.9f);
		int edge = FxCanvas.argb(scope.lineColor(), alpha);
		Vec3 wrist = p.wing(side, WING_WRIST);
		Vec3 low = p.wing(side, WING_ROOT_LOW);
		// 막: 손목에서 부채꼴로 채운다. 뼈대 끝 사이는 안쪽으로 파인 곡선
		p.canvas().quad(wrist, p.wing(side, WING_ROOT), low, wrist, inner, inner, outer, inner);
		for (int i = 0; i < WING_TIPS.length; i++) {
			double[] from = WING_TIPS[i];
			double[] to = i + 1 < WING_TIPS.length ? WING_TIPS[i + 1] : WING_ROOT_LOW;
			double[] bend = {mid(from[0], to[0], WING_WRIST[0]), mid(from[1], to[1], WING_WRIST[1])};
			Vec3 previous = p.wing(side, from);
			for (int k = 1; k <= CURVE_SEGMENTS; k++) {
				Vec3 next = p.wing(side, curve(from, bend, to, (double) k / CURVE_SEGMENTS));
				p.canvas().quad(wrist, previous, next, wrist, inner, outer, outer, inner);
				strip(p, previous, next, 0.022, 0.022, edge);
				previous = next;
			}
		}
		// 뼈대: 빛나는 테두리 위에 어두운 뼈
		int dark = FxCanvas.argb(scope.darkColor(), alpha);
		Vec3 root = p.wing(side, WING_ROOT);
		Vec3 claw = p.wing(side, new double[] {WING_WRIST[0] - 0.02, WING_WRIST[1] + 0.38});
		for (int pass = 0; pass < 2; pass++) {
			int color = pass == 0 ? edge : dark;
			double grow = pass == 0 ? 0.022 : 0.0;
			strip(p, root, wrist, 0.085 + grow, 0.06 + grow, color);
			strip(p, wrist, claw, 0.06 + grow, 0.0, color);
			for (double[] tip : WING_TIPS) {
				strip(p, wrist, p.wing(side, tip), 0.05 + grow, 0.008, color);
			}
		}
	}

	private static double mid(double a, double b, double toward) {
		double m = (a + b) / 2.0;
		return m + (toward - m) * SCALLOP * 2.0; // 곡선은 휘는 점까지 절반만 다가간다
	}

	/** 두 점을 잇는 끝이 가늘어지는 띠 (문양 평면 위). half는 반경 1 기준. */
	private static void strip(Plane p, Vec3 from, Vec3 to, double halfFrom, double halfTo, int color) {
		Vec3 normal = to.subtract(from).cross(p.axis());
		if (normal.lengthSqr() < 1.0E-10) {
			return;
		}
		normal = normal.normalize();
		Vec3 a = normal.scale(halfFrom * p.radius());
		Vec3 b = normal.scale(halfTo * p.radius());
		p.canvas().quad(from.add(a), to.add(b), to.subtract(b), from.subtract(a), color);
	}

	// ---------- 뿔 ----------

	private static void horn(Plane p, double side, double grow, int baseColor, int tipColor, float alpha) {
		int color0 = FxCanvas.argb(baseColor, alpha);
		int color1 = FxCanvas.argb(tipColor, alpha);
		Vec3 previousA = null;
		Vec3 previousB = null;
		for (int k = 0; k <= CURVE_SEGMENTS; k++) {
			double t = (double) k / CURVE_SEGMENTS;
			double[] c = curve(HORN_BASE, HORN_BEND, HORN_TIP, t);
			double tx = 2.0 * (1.0 - t) * (HORN_BEND[0] - HORN_BASE[0]) + 2.0 * t * (HORN_TIP[0] - HORN_BEND[0]);
			double ty = 2.0 * (1.0 - t) * (HORN_BEND[1] - HORN_BASE[1]) + 2.0 * t * (HORN_TIP[1] - HORN_BEND[1]);
			double length = Math.max(1.0E-6, Math.hypot(tx, ty));
			double half = HORN_WIDTH * (1.0 - t) + (grow - 1.0) * 0.08;
			double nx = -ty / length * half;
			double ny = tx / length * half;
			Vec3 a = p.at(side, c[0] + nx, c[1] + ny);
			Vec3 b = p.at(side, c[0] - nx, c[1] - ny);
			if (previousA != null) {
				int from = t <= 0.6 ? color0 : color1;
				p.canvas().quad(previousA, a, b, previousB, from);
			}
			previousA = a;
			previousB = b;
		}
	}

	/** 2차 베지어 곡선 위의 점. */
	private static double[] curve(double[] a, double[] bend, double[] b, double t) {
		double u = 1.0 - t;
		return new double[] {u * u * a[0] + 2.0 * u * t * bend[0] + t * t * b[0],
				u * u * a[1] + 2.0 * u * t * bend[1] + t * t * b[1]};
	}
}

package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.skill.fx.MagicCircle;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 여러 겹 원형 마법진을 그린다 ({@link com.touhoumod.client.render.FxLayer#SOLID}로 그릴 것).
 * 원마다 색과 회전 속도가 다르고, 원 안쪽을 따라 룬 무늬가 함께 돈다. 바깥 원부터 차례로 한 바퀴 그려지며 나타난다.
 * 매 프레임 그리므로 회전이 부드럽다.
 */
public final class MagicCircleShape {
	/** 원 한 바퀴를 나누는 조각 수. */
	private static final int RING_SEGMENTS = 96;

	/**
	 * 룬 무늬 모양들. 획(점 목록)의 목록이며 좌표는 x = 원 둘레 방향, y = 바깥 방향 (-1~1).
	 * 원을 따라 차례로 돌아가며 쓴다.
	 */
	private static final double[][][][] GLYPHS = {
			{{{0, -1}, {0, 1}}},                                                    // ㅣ
			{{{-0.8, -1}, {0, 1}, {0.8, -1}}},                                      // Λ
			{{{0, -1}, {0, 1}}, {{-0.6, 0.4}, {0, 1}, {0.6, 0.4}}},                 // 화살표
			{{{0, 1}, {0.7, 0}, {0, -1}, {-0.7, 0}, {0, 1}}},                       // ◇
			{{{0, -1}, {0, 1}}, {{0, 0.5}, {0.6, 0.5}}, {{0, -0.1}, {0.6, -0.1}}},  // ㅑ 비슷한 모양
			{{{-0.6, 1}, {0.6, 1}}, {{0, 1}, {0, -1}}},                             // T
			{{{-0.6, -1}, {0.6, 1}}, {{0.6, -1}, {-0.6, 1}}},                       // X
	};

	private MagicCircleShape() {
	}

	/**
	 * @param center  마법진 중심 (카메라 기준 좌표)
	 * @param right   마법진 평면의 오른쪽 (마법진을 뒤에서 보는 시전자 기준)
	 * @param up      마법진 평면의 위쪽
	 * @param seconds 마법진이 생긴 뒤 지난 시간 (초, 소수)
	 * @param alpha   불투명도 (0~1)
	 */
	public static void draw(FxCanvas canvas, Vec3 center, Vec3 right, Vec3 up, MagicCircle circle, double seconds,
			float alpha) {
		List<MagicCircle.Ring> rings = circle.rings();
		for (int i = 0; i < rings.size(); i++) {
			MagicCircle.Ring ring = rings.get(i);
			double shown = circle.growSeconds() <= 0.0
					? (seconds >= i * circle.staggerSeconds() ? 1.0 : 0.0)
					: Math.min(1.0, (seconds - i * circle.staggerSeconds()) / circle.growSeconds());
			if (shown <= 0.0) {
				continue;
			}
			double spin = ring.spinPerSecond() * seconds;
			int color = FxCanvas.argb(ring.color(), alpha);

			// 원 선: 맨 위에서 시작해 시계 방향으로 shown만큼 그려진 호
			int segments = Math.max(2, (int) Math.ceil(RING_SEGMENTS * shown));
			double inner = ring.radius() - circle.lineWidth() / 2.0;
			double outer = ring.radius() + circle.lineWidth() / 2.0;
			for (int s = 0; s < segments; s++) {
				double a0 = Math.PI * 2.0 * shown * s / segments + spin;
				double a1 = Math.PI * 2.0 * shown * (s + 1) / segments + spin;
				canvas.quad(polar(center, right, up, a0, inner), polar(center, right, up, a0, outer),
						polar(center, right, up, a1, outer), polar(center, right, up, a1, inner), color);
			}

			// 룬 무늬: 원 선 안쪽을 따라, 원과 함께 돈다
			if (ring.runeSpacing() > 0.0) {
				int runes = Math.max(3, (int) Math.round(2.0 * Math.PI * ring.radius() / ring.runeSpacing()));
				double runeRadius = ring.radius() - circle.runeInset();
				for (int j = 0; j < runes; j++) {
					double f = (j + 0.5) / runes;
					if (f > shown) {
						break;
					}
					drawGlyph(canvas, center, right, up, GLYPHS[(j + i * 3) % GLYPHS.length],
							Math.PI * 2.0 * f + spin, runeRadius, circle.runeSize(), circle.runeStroke(), color);
				}
			}
		}
	}

	/** 마법진 평면 위의 점. 각도 a는 맨 위(up)에서 시작해 시계 방향(시전자 기준)으로 잰다. */
	private static Vec3 polar(Vec3 center, Vec3 right, Vec3 up, double a, double r) {
		return center.add(right.scale(Math.sin(a) * r)).add(up.scale(Math.cos(a) * r));
	}

	/** 각도 angle, 반경 radius 자리에 룬 하나를 그린다. 획마다 굵기 stroke인 가는 띠로 잇는다. */
	private static void drawGlyph(FxCanvas canvas, Vec3 center, Vec3 right, Vec3 up, double[][][] glyph,
			double angle, double radius, double size, double stroke, int color) {
		// 마법진 평면 좌표(u = 오른쪽, v = 위)에서 둘레 방향 t, 바깥 방향 n
		double tu = Math.cos(angle);
		double tv = -Math.sin(angle);
		double nu = Math.sin(angle);
		double nv = Math.cos(angle);
		for (double[][] line : glyph) {
			for (int k = 0; k + 1 < line.length; k++) {
				double au = nu * radius + (tu * line[k][0] + nu * line[k][1]) * size;
				double av = nv * radius + (tv * line[k][0] + nv * line[k][1]) * size;
				double bu = nu * radius + (tu * line[k + 1][0] + nu * line[k + 1][1]) * size;
				double bv = nv * radius + (tv * line[k + 1][0] + nv * line[k + 1][1]) * size;
				double du = bu - au;
				double dv = bv - av;
				double len = Math.sqrt(du * du + dv * dv);
				if (len < 1.0E-6) {
					continue;
				}
				// 획에 수직으로 굵기의 절반, 끝은 굵기의 절반만큼 늘려 꺾이는 곳이 끊겨 보이지 않게
				double pu = -dv / len * stroke / 2.0;
				double pv = du / len * stroke / 2.0;
				double eu = du / len * stroke / 2.0;
				double ev = dv / len * stroke / 2.0;
				canvas.quad(plane(center, right, up, au - eu + pu, av - ev + pv),
						plane(center, right, up, bu + eu + pu, bv + ev + pv),
						plane(center, right, up, bu + eu - pu, bv + ev - pv),
						plane(center, right, up, au - eu - pu, av - ev - pv), color);
			}
		}
	}

	private static Vec3 plane(Vec3 center, Vec3 right, Vec3 up, double u, double v) {
		return center.add(right.scale(u)).add(up.scale(v));
	}
}

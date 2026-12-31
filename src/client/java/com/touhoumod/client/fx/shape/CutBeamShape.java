package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.skill.fx.BeamVisual;
import com.touhoumod.skill.shield.ShieldCut;
import com.touhoumod.skill.shield.ShieldPlane;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 방패에 일부가 가려진 빔. {@link BeamShape}와 같은 원리(카메라 반대쪽 면만, 바깥 층부터)로 그리되, 가려진 부분은 방패에서 끝나고
 * 방패 밖은 끝까지 이어진다. 잘려서 드러난 면(방패 앞의 끝면, 방패 가장자리를 따라 뒤로 이어지는 옆면)도 층 색으로 막는다.
 */
public final class CutBeamShape {
	private static final int SIDES = 192;
	/** 끝면과 잘린 옆면을 나누는 크기 (블록). */
	private static final double CELL = 0.08;
	private static final double EPSILON = 1.0E-3;

	private CutBeamShape() {
	}

	/** @param cuts 가리는 방패들 (카메라 기준 좌표). 나머지는 {@link BeamShape#draw}와 같다 */
	public static void draw(FxCanvas canvas, Vec3 start, Vec3 axis, Vec3 right, Vec3 up, List<BeamVisual.Layer> layers,
			double radius, double length, float alpha, List<ShieldCut> cuts) {
		if (radius <= 0.0 || length <= 0.0 || alpha <= 0f) {
			return;
		}
		Vec3[] dirs = new Vec3[SIDES + 1];
		for (int k = 0; k <= SIDES; k++) {
			double a = Math.PI * 2.0 * k / SIDES;
			dirs[k] = right.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
		}
		boolean startCapVisible = axis.dot(start) < 0.0;
		for (int i = layers.size() - 1; i >= 0; i--) {
			BeamVisual.Layer layer = layers.get(i);
			double inner = i == 0 ? 0.0 : layers.get(i - 1).radius() * radius;
			double outer = layer.radius() * radius;
			int color = FxCanvas.argb(layer.color(), layer.alpha() * alpha);
			int rings = Math.max(1, (int) Math.ceil((outer - inner) / CELL));
			for (int k = 0; k < SIDES; k++) {
				Vec3 middle = dirs[k].add(dirs[k + 1]).normalize();
				Vec3 p0 = start.add(dirs[k].scale(outer));
				Vec3 p1 = start.add(dirs[k + 1].scale(outer));
				if (middle.dot(p0) > 0.0) {
					ShieldCut cut = first(cuts, start.add(middle.scale(outer)), axis, length);
					canvas.quad(p0, p1, end(p1, axis, length, cut), end(p0, axis, length, cut), color);
				}
				if (startCapVisible) {
					canvas.quad(start.add(dirs[k].scale(inner)), p0, p1, start.add(dirs[k + 1].scale(inner)), color);
				}
				for (int j = 0; j < rings; j++) { // 끝면: 방패에 막힌 칸은 방패 앞, 아니면 사거리 끝
					double r0 = inner + (outer - inner) * j / rings;
					double r1 = inner + (outer - inner) * (j + 1) / rings;
					ShieldCut cut = first(cuts, start.add(middle.scale((r0 + r1) / 2.0)), axis, length);
					Vec3 a = end(start.add(dirs[k].scale(r0)), axis, length, cut);
					Vec3 normal = cut == null ? axis : cut.plane().forward().scale(-1.0);
					if (normal.dot(a) > 0.0) {
						canvas.quad(a, end(start.add(dirs[k].scale(r1)), axis, length, cut),
								end(start.add(dirs[k + 1].scale(r1)), axis, length, cut),
								end(start.add(dirs[k + 1].scale(r0)), axis, length, cut), color);
					}
				}
			}
			for (ShieldCut cut : cuts) {
				walls(canvas, start, axis, inner, outer, length, color, cut, cuts);
			}
		}
	}

	/** 방패 가장자리를 따라 뒤로 이어지는 잘린 옆면 중, 이 층(축에서 inner~outer)에 드는 부분. */
	private static void walls(FxCanvas canvas, Vec3 start, Vec3 axis, double inner, double outer, double length,
			int color, ShieldCut cut, List<ShieldCut> cuts) {
		ShieldPlane plane = cut.plane();
		Vec3 side = plane.right().scale(plane.width() / 2.0);
		Vec3 top = new Vec3(0.0, plane.height(), 0.0);
		Vec3[] corners = {plane.bottom().subtract(side), plane.bottom().add(side), plane.bottom().add(side).add(top),
				plane.bottom().subtract(side).add(top)};
		Vec3 center = plane.bottom().add(top.scale(0.5));
		for (int e = 0; e < 4; e++) {
			Vec3 from = corners[e];
			Vec3 to = corners[(e + 1) % 4];
			Vec3 mid = from.lerp(to, 0.5);
			Vec3 inward = center.subtract(mid).normalize(); // 남은 빔에서 잘린 쪽을 향하는 방향
			Vec3 normal = to.subtract(from).cross(axis);
			if (normal.dot(inward) < 0.0) {
				normal = normal.scale(-1.0);
			}
			if (normal.dot(mid) <= 0.0) {
				continue;
			}
			int count = Math.max(1, (int) Math.ceil(from.distanceTo(to) / CELL));
			for (int i = 0; i < count; i++) {
				Vec3 q = from.lerp(to, (i + 0.5) / count);
				double along = q.subtract(start).dot(axis);
				double distance = q.distanceTo(start.add(axis.scale(along)));
				if (along < 0.0 || along >= length || distance < inner || distance >= outer) {
					continue;
				}
				Vec3 kept = q.subtract(inward.scale(EPSILON)).subtract(axis.scale(along));
				double reach = ShieldCut.reach(cuts, kept, axis, length);
				if (reach > along) {
					Vec3 a = from.lerp(to, (double) i / count);
					Vec3 b = from.lerp(to, (double) (i + 1) / count);
					Vec3 back = axis.scale(reach - along);
					canvas.quad(a, b, b.add(back), a.add(back), color);
				}
			}
		}
	}

	/** p에서 뻗는 선을 처음 막는 방패 (없으면 null). */
	private static ShieldCut first(List<ShieldCut> cuts, Vec3 p, Vec3 axis, double length) {
		ShieldCut best = null;
		double distance = length;
		for (ShieldCut cut : cuts) {
			double reach = ShieldCut.reach(List.of(cut), p, axis, length);
			if (reach < distance) {
				distance = reach;
				best = cut;
			}
		}
		return best;
	}

	/** p에서 뻗는 선이 cut의 판(없으면 사거리 끝)에 닿는 곳. */
	private static Vec3 end(Vec3 p, Vec3 axis, double length, ShieldCut cut) {
		if (cut == null) {
			return p.add(axis.scale(length));
		}
		double distance = -cut.plane().ahead(p) / axis.dot(cut.plane().forward());
		return p.add(axis.scale(Math.max(0.0, Math.min(length, distance))));
	}
}

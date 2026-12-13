package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.skill.fx.BeamVisual;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 층층이 쌓인 원기둥 빔을 그린다 ({@link com.touhoumod.client.render.FxLayer#SOLID}로 그릴 것).
 *
 * <h2>층이 또렷한 띠로 보이는 원리</h2>
 * 빔은 반경이 다른 원통 여러 겹(층)이다. 각 원통에서 카메라 반대쪽을 향한 면(안쪽 면)만 그린다.
 * 깊이 검사 때문에 화면의 각 지점에는 "그 시선이 지나가는 원통 중 가장 안쪽 원통"의 면만 남는다.
 * 그래서 어느 방향에서 보든 중심축에 가까운 시선은 중심 색, 바깥으로 갈수록 바깥 층 색이 섞이지 않고 또렷하게 보이며,
 * 가장 바깥 원통 밖에서는 바로 끊긴다. 빔 축 방향(시전자 시점)에서 보면 동심원 터널로 보인다.
 *
 * <h2>반투명 (시전자 화면)</h2>
 * 한 시선 위에서는 안쪽 원통의 면이 바깥 원통의 면보다 항상 카메라에 가깝다.
 * 그래서 안쪽 층부터 그리면 가까운 면이 먼저 깊이를 기록해 먼 면이 겹쳐 비치지 않고, 띠가 그대로 반투명해진다.
 */
public final class BeamShape {
	/** 원통 둘레를 나누는 면 수. 클수록 둥글다. */
	private static final int SIDES = 48;

	private BeamShape() {
	}

	/**
	 * @param start  빔 시작면 중심 (카메라 기준 좌표)
	 * @param axis   빔 방향 (단위 벡터)
	 * @param right  axis에 수직인 단위 벡터
	 * @param up     axis, right에 수직인 단위 벡터
	 * @param layers 층 목록 (안쪽부터 바깥쪽)
	 * @param radius 빔 반경 (층 반경은 이 값에 대한 비율)
	 * @param length 빔 길이
	 * @param alpha  불투명도 (0~1)
	 */
	public static void draw(FxCanvas canvas, Vec3 start, Vec3 axis, Vec3 right, Vec3 up, List<BeamVisual.Layer> layers,
			double radius, double length, float alpha) {
		if (radius <= 0.0 || length <= 0.0 || alpha <= 0f) {
			return;
		}
		Vec3 along = axis.scale(length);
		Vec3 end = start.add(along);
		// 면의 바깥 방향 n, 면 위의 점 p에 대해 n·p > 0 이면 카메라(원점) 반대쪽을 향한 면이다.
		boolean startCapVisible = axis.dot(start) < 0.0; // 시작면 (바깥 방향 -axis)
		boolean endCapVisible = axis.dot(end) > 0.0;     // 끝면 (바깥 방향 +axis)

		Vec3[] dirs = new Vec3[SIDES + 1];
		for (int k = 0; k <= SIDES; k++) {
			double a = Math.PI * 2.0 * k / SIDES;
			dirs[k] = right.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
		}

		double innerRadius = 0.0;
		for (BeamVisual.Layer layer : layers) { // 안쪽부터 = 카메라에서 가까운 면부터
			double r = layer.radius() * radius;
			int color = FxCanvas.argb(layer.color(), layer.alpha() * alpha);
			for (int k = 0; k < SIDES; k++) {
				Vec3 normal = dirs[k].add(dirs[k + 1]).normalize();
				Vec3 p0 = start.add(dirs[k].scale(r));
				if (normal.dot(p0) > 0.0) {
					Vec3 p1 = start.add(dirs[k + 1].scale(r));
					canvas.quad(p0, p1, p1.add(along), p0.add(along), color);
				}
				if (startCapVisible) {
					canvas.quad(start.add(dirs[k].scale(innerRadius)), start.add(dirs[k].scale(r)),
							start.add(dirs[k + 1].scale(r)), start.add(dirs[k + 1].scale(innerRadius)), color);
				}
				if (endCapVisible) {
					canvas.quad(end.add(dirs[k].scale(innerRadius)), end.add(dirs[k].scale(r)),
							end.add(dirs[k + 1].scale(r)), end.add(dirs[k + 1].scale(innerRadius)), color);
				}
			}
			innerRadius = r;
		}
	}
}

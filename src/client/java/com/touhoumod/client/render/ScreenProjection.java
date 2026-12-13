package com.touhoumod.client.render;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * 월드 위치 → 화면 위치 변환 (HUD에 월드 표시를 띄울 때). 월드를 그릴 때({@link FxRender})마다
 * 그 프레임의 카메라 위치와 투영 행렬을 기억해 두고, 같은 프레임의 HUD가 이것으로 계산한다.
 * 화면 흔들림(걷기 흔들림)은 반영하지 않는다.
 */
public final class ScreenProjection {
	/**
	 * 변환 결과.
	 *
	 * @param inFront 카메라 앞쪽인지 (뒤쪽이면 x, y는 의미 없음)
	 * @param x       화면 가로 위치 (-1 왼쪽 끝 ~ 1 오른쪽 끝)
	 * @param y       화면 세로 위치 (-1 아래 끝 ~ 1 위 끝)
	 * @param dirX    화면 가운데에서 본 방향 (오른쪽 +). 뒤쪽에 있어도 맞는 방향이다.
	 * @param dirY    화면 가운데에서 본 방향 (위쪽 +).
	 */
	public record Point(boolean inFront, double x, double y, double dirX, double dirY) {
	}

	private static final Matrix4f MATRIX = new Matrix4f();
	private static Vec3 camera;

	private ScreenProjection() {
	}

	/** FxRender가 매 프레임 부른다. */
	static void capture(Vec3 cameraPos, Matrix4f projection, Matrix4f viewRotation) {
		if (cameraPos == null || projection == null || viewRotation == null) {
			return;
		}
		camera = cameraPos;
		MATRIX.set(projection).mul(viewRotation);
	}

	/** 아직 월드를 한 번도 그리지 않았으면 null. */
	public static Point project(Vec3 world) {
		Vec3 cam = camera;
		if (cam == null) {
			return null;
		}
		Vector4f v = new Vector4f((float) (world.x - cam.x), (float) (world.y - cam.y), (float) (world.z - cam.z), 1f);
		MATRIX.transform(v);
		boolean inFront = v.w > 1.0e-4f;
		double x = inFront ? v.x / v.w : 0.0;
		double y = inFront ? v.y / v.w : 0.0;
		return new Point(inFront, x, y, v.x, v.y);
	}

	/** 마지막으로 그린 프레임의 카메라 위치. */
	public static Vec3 camera() {
		return camera;
	}
}

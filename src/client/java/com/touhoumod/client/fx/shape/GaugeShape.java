package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.skill.fx.FxShapes;
import net.minecraft.world.phys.Vec3;

/**
 * 항상 보는 사람 쪽을 바라보는 게이지 바와 작은 마름모 표시 ({@link com.touhoumod.client.render.FxLayer#GLOW}로 그릴 것).
 * 점령 게이지 말고도 체력바, 충전 게이지 등에 같이 쓸 수 있다.
 */
public final class GaugeShape {
	private GaugeShape() {
	}

	/**
	 * 가로 게이지 바. 왼쪽부터 progress만큼 채워진다 (보는 사람 기준 왼쪽 → 오른쪽).
	 *
	 * @param center     바 중심 (카메라 기준 좌표)
	 * @param width      가로 길이
	 * @param height     세로 길이
	 * @param border     테두리 굵기
	 * @param progress   채워진 비율 (0~1)
	 * @param background 배경 (0xAARRGGBB)
	 * @param fill       채움 (0xAARRGGBB)
	 * @param borderArgb 테두리 (0xAARRGGBB)
	 */
	public static void bar(FxCanvas canvas, Vec3 center, double width, double height, double border,
			double progress, int background, int fill, int borderArgb) {
		Vec3[] basis = facing(center);
		if (basis == null) {
			return;
		}
		Vec3 right = basis[0];
		Vec3 up = basis[1];
		double hw = width / 2.0;
		double hh = height / 2.0;
		rect(canvas, center, right, up, -hw, -hh, hw, hh, background);
		double p = Math.max(0.0, Math.min(1.0, progress));
		if (p > 0.0) {
			rect(canvas, center, right, up, -hw, -hh, -hw + width * p, hh, fill);
		}
		// 테두리 (바깥쪽으로 border만큼)
		rect(canvas, center, right, up, -hw - border, hh, hw + border, hh + border, borderArgb);
		rect(canvas, center, right, up, -hw - border, -hh - border, hw + border, -hh, borderArgb);
		rect(canvas, center, right, up, -hw - border, -hh, -hw, hh, borderArgb);
		rect(canvas, center, right, up, hw, -hh, hw + border, hh, borderArgb);
	}

	/**
	 * 작은 마름모 표시 (얇은 테두리 포함).
	 *
	 * @param size       중심에서 꼭짓점까지 거리
	 * @param argb       안쪽 색 (0xAARRGGBB)
	 * @param borderArgb 테두리 색 (0xAARRGGBB)
	 * @param border     테두리 굵기
	 */
	public static void diamond(FxCanvas canvas, Vec3 center, double size, int argb, int borderArgb, double border) {
		Vec3[] basis = facing(center);
		if (basis == null) {
			return;
		}
		Vec3 right = basis[0];
		Vec3 up = basis[1];
		double outer = size + border * 1.4142;
		canvas.quad(center.add(up.scale(outer)), center.add(right.scale(outer)), center.add(up.scale(-outer)),
				center.add(right.scale(-outer)), borderArgb);
		canvas.quad(center.add(up.scale(size)), center.add(right.scale(size)), center.add(up.scale(-size)),
				center.add(right.scale(-size)), argb);
	}

	/** 카메라(원점)를 바라보는 평면의 오른쪽, 위쪽 (보는 사람 기준). */
	private static Vec3[] facing(Vec3 center) {
		double distance = center.length();
		if (distance < 1.0E-4) {
			return null;
		}
		return FxShapes.perpendicularBasis(center.scale(1.0 / distance));
	}

	private static void rect(FxCanvas canvas, Vec3 center, Vec3 right, Vec3 up, double x0, double y0, double x1,
			double y1, int argb) {
		canvas.quad(point(center, right, up, x0, y0), point(center, right, up, x1, y0),
				point(center, right, up, x1, y1), point(center, right, up, x0, y1), argb);
	}

	private static Vec3 point(Vec3 center, Vec3 right, Vec3 up, double x, double y) {
		return center.add(right.scale(x)).add(up.scale(y));
	}
}

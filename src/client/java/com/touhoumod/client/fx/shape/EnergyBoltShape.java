package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.skill.fx.FxShapes;
import net.minecraft.world.phys.Vec3;

/**
 * 날아가는 에너지 덩어리 ({@link com.touhoumod.client.render.FxLayer#GLOW}로 그릴 것): 밝은 머리, 뒤로 가늘어지는 꼬리,
 * 꼬리를 감으며 도는 빛줄기. 꼬리는 항상 보는 사람 쪽을 향하는 띠라 어느 방향에서도 굵기가 같다.
 */
public final class EnergyBoltShape {
	private static final int SEGMENTS = 20;
	private static final int STRANDS = 4;

	private EnergyBoltShape() {
	}

	/**
	 * @param head      머리 중심 (카메라 기준 좌표)
	 * @param direction 날아가는 방향 (단위 벡터)
	 * @param length    꼬리 길이 (블록)
	 * @param size      머리 반지름 (블록)
	 * @param core      가운데 색, mid 중간 색, accent 감는 빛줄기 색 (0xRRGGBB)
	 * @param seconds   지난 시간 (빛줄기가 돈다)
	 */
	public static void draw(FxCanvas canvas, Vec3 head, Vec3 direction, double length, double size, int core, int mid,
			int accent, double seconds, float alpha) {
		if (length > 0.0) {
			tail(canvas, head, direction, length, size * 2.4, mid, alpha * 0.5f);
			tail(canvas, head, direction, length * 0.85, size * 1.3, mid, alpha * 0.9f);
			tail(canvas, head, direction, length * 0.6, size * 0.55, core, alpha);
			strands(canvas, head, direction, length, size, accent, seconds, alpha);
		}
		GlowOrbShape.draw(canvas, head, size * 0.6, size * 2.8, mid, mid, alpha * 0.85f);
		GlowOrbShape.draw(canvas, head, size * 0.35, size * 1.05, core, core, alpha);
	}

	/** 머리에서 뒤로 가늘어지며 옅어지는 띠. 가운데가 진하고 양옆은 투명하다. */
	private static void tail(FxCanvas canvas, Vec3 head, Vec3 direction, double length, double halfWidth, int color,
			float alpha) {
		Vec3 previous = null;
		Vec3 previousSide = null;
		int previousColor = 0;
		int clear = FxCanvas.argb(color, 0f);
		for (int i = 0; i <= SEGMENTS; i++) {
			double k = (double) i / SEGMENTS;
			Vec3 at = head.subtract(direction.scale(length * k));
			Vec3 side = side(direction, at).scale(halfWidth * Math.pow(1.0 - k, 0.8));
			int now = FxCanvas.argb(color, alpha * (float) (1.0 - k));
			if (previous != null) {
				canvas.quad(previous.subtract(previousSide), previous, at, at.subtract(side), clear, previousColor, now, clear);
				canvas.quad(previous, previous.add(previousSide), at.add(side), at, previousColor, clear, clear, now);
			}
			previous = at;
			previousSide = side;
			previousColor = now;
		}
	}

	private static void strands(FxCanvas canvas, Vec3 head, Vec3 direction, double length, double size, int color,
			double seconds, float alpha) {
		Vec3[] basis = FxShapes.perpendicularBasis(direction);
		int steps = SEGMENTS * 2;
		for (int s = 0; s < STRANDS; s++) {
			Vec3 previous = null;
			for (int i = 0; i <= steps; i++) {
				double k = (double) i / steps;
				double angle = s * 2.0 * Math.PI / STRANDS + k * 7.0 - seconds * 18.0;
				double radius = size * (0.9 + 0.9 * Math.sin(Math.PI * Math.min(1.0, k * 1.6)));
				Vec3 at = head.subtract(direction.scale(length * 0.9 * k))
						.add(basis[0].scale(Math.cos(angle) * radius)).add(basis[1].scale(Math.sin(angle) * radius));
				if (previous != null) {
					streak(canvas, previous, at, size * 0.09 * (1.0 - k * 0.7), FxCanvas.argb(color, alpha * (float) (1.0 - k)));
				}
				previous = at;
			}
		}
	}

	/** 두 점을 잇는 가는 빛줄기 (보는 사람 쪽을 향한다). */
	static void streak(FxCanvas canvas, Vec3 from, Vec3 to, double halfWidth, int argb) {
		Vec3 along = to.subtract(from);
		if (along.lengthSqr() < 1.0E-8) {
			return;
		}
		Vec3 side = side(along.normalize(), from).scale(halfWidth);
		canvas.quad(from.subtract(side), from.add(side), to.add(side), to.subtract(side), argb);
	}

	/** 방향에 수직이면서 화면에 나란한 쪽 (카메라가 원점). */
	private static Vec3 side(Vec3 direction, Vec3 at) {
		Vec3 side = direction.cross(at);
		return side.lengthSqr() < 1.0E-8 ? FxShapes.perpendicularBasis(direction)[0] : side.normalize();
	}
}

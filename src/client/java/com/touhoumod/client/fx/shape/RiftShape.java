package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.skill.tenshi.RiftBeam;
import net.minecraft.world.phys.Vec3;

/** 허공에 벌어진 균열: 짙은 남색 속, 하늘색으로 빛나는 삐죽삐죽한 테두리와 옆으로 뻗은 금. 빔이 나오는 쪽을 향해 서 있다. */
public final class RiftShape {
	private static final int STEPS = 26;
	private static final int DEEP = 0x0C0A26;
	private static final int INNER = 0x2B2C86;
	private static final int EDGE = 0x8FE6FF;
	private static final int AURA = 0x3E7BFF;
	private static final double EDGE_WIDTH = 0.09;
	private static final int BRANCHES = 7;

	private RiftShape() {
	}

	/** 삐죽삐죽한 정도 (자리마다 정해진 값). */
	private static double jag(int i, int side) {
		double v = Math.sin(i * 12.9898 + side * 47.3) * 43758.5453;
		return v - Math.floor(v);
	}

	/**
	 * 속과 테두리 ({@link com.touhoumod.client.render.FxLayer#SOLID}).
	 *
	 * @param tall 세로로 갈라진 정도 (0~1), wide 옆으로 벌어진 정도 (0~1)
	 */
	public static void body(FxCanvas canvas, RiftBeam beam, Vec3 camera, double tall, double wide) {
		Vec3 back = beam.axis().scale(-0.02);
		for (int i = 0; i < STEPS; i++) {
			for (int side = -1; side <= 1; side += 2) {
				Vec3 c0 = point(beam, camera, i, 0, tall, wide, 0.0);
				Vec3 c1 = point(beam, camera, i + 1, 0, tall, wide, 0.0);
				Vec3 e0 = point(beam, camera, i, side, tall, wide, 0.0);
				Vec3 e1 = point(beam, camera, i + 1, side, tall, wide, 0.0);
				canvas.quad(c0, e0, e1, c1, 0xFF000000 | DEEP, 0xFF000000 | INNER, 0xFF000000 | INNER, 0xFF000000 | DEEP);
				canvas.quad(e0.add(back), point(beam, camera, i, side, tall, wide, EDGE_WIDTH).add(back),
						point(beam, camera, i + 1, side, tall, wide, EDGE_WIDTH).add(back), e1.add(back), 0xFF000000 | EDGE);
			}
		}
	}

	/** 둘레의 푸른 빛과 옆으로 뻗은 금 ({@link com.touhoumod.client.render.FxLayer#GLOW}). */
	public static void glow(FxCanvas canvas, RiftBeam beam, Vec3 camera, double tall, double wide, float alpha) {
		int near = FxCanvas.argb(AURA, 0.55f * alpha);
		int far = FxCanvas.argb(AURA, 0f);
		for (int i = 0; i < STEPS; i++) {
			for (int side = -1; side <= 1; side += 2) {
				canvas.quad(point(beam, camera, i, side, tall, wide, 0.0), point(beam, camera, i, side, tall, wide, 0.55),
						point(beam, camera, i + 1, side, tall, wide, 0.55), point(beam, camera, i + 1, side, tall, wide, 0.0),
						near, far, far, near);
			}
		}
		for (int i = 0; i < BRANCHES; i++) {
			int side = i % 2 == 0 ? 1 : -1;
			Vec3 at = point(beam, camera, 4 + i * 3, side, tall, wide, 0.0);
			for (int k = 0; k < 3; k++) {
				Vec3 next = at.add(beam.right().scale(side * (0.18 + 0.25 * jag(i, k)) * wide))
						.add(beam.up().scale((jag(i, k + 9) - 0.5) * 0.5 * wide));
				EnergyBoltShape.streak(canvas, at, next, 0.035 - 0.01 * k, FxCanvas.argb(EDGE, alpha * (1f - 0.25f * k)));
				at = next;
			}
		}
	}

	private static Vec3 point(RiftBeam beam, Vec3 camera, int step, int side, double tall, double wide, double grow) {
		double v = -1.0 + 2.0 * step / STEPS;
		double half = beam.width() / 2.0 * RiftBeam.profile(v) * wide * (0.85 + 0.4 * jag(step, side));
		double tip = grow * Math.max(0.0, Math.abs(v) - 0.8) * 5.0;
		return beam.center().subtract(camera)
				.add(beam.up().scale(v * (beam.height() / 2.0 * tall + tip)))
				.add(beam.right().scale(side * (half + grow)));
	}
}

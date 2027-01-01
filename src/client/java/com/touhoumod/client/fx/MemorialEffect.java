package com.touhoumod.client.fx;

import com.touhoumod.client.fx.shape.EnergyBoltShape;
import com.touhoumod.client.fx.shape.GroundRingShape;
import com.touhoumod.client.fx.shape.ImpactShape;
import com.touhoumod.client.fx.shape.LightBeamShape;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.network.MemorialPayload;
import com.touhoumod.util.Ticks;
import net.minecraft.world.phys.Vec3;

/**
 * 르무엔 "강제적인 추모": 적의 발밑에 찍힌 분홍 조준점과, 하늘에서 수직으로 떨어지는 큰 탄 (가운데는 하얗고 겉은 분홍).
 * 탄은 서버가 데미지를 주는 틱에 정확히 땅에 닿는다.
 */
final class MemorialEffect extends ClientEffect {
	private static final int PINK = 0xFF5FB0;
	private static final int LIGHT_PINK = 0xFFC0E4;
	private static final int WHITE = 0xFFFFFF;
	private static final Vec3 DOWN = new Vec3(0.0, -1.0, 0.0);
	/** 탄이 떨어지는 시간 (틱), 떨어지기 시작하는 높이, 탄 뒤로 이어지는 빛의 길이 (블록). */
	private static final double FALL_TICKS = 10.0;
	private static final double FALL_HEIGHT = 26.0;
	private static final double BEAM_LENGTH = 30.0;
	/** 땅에 닿은 뒤 퍼지며 사라지는 시간 (틱). */
	private static final int BURST_TICKS = 14;
	private static final double RING_WIDTH = 0.16;
	/** 바닥과 겹쳐 깜빡이지 않게 띄우는 높이. */
	private static final double LIFT = 0.04;

	private final MemorialPayload payload;

	MemorialEffect(MemorialPayload payload, boolean viewedByCaster) {
		super(payload.castId(), viewedByCaster);
		this.payload = payload;
	}

	@Override
	public int durationTicks() {
		return payload.windupTicks() + BURST_TICKS;
	}

	@Override
	public void render(FxFrame frame, double age) {
		double burst = (age - payload.windupTicks()) / BURST_TICKS;
		double fall = (age - payload.windupTicks() + FALL_TICKS) / FALL_TICKS;
		frame.draw(FxLayer.GLOW, canvas -> {
			for (int i = 0; i < payload.marks().size(); i++) {
				Vec3 at = payload.marks().get(i).subtract(frame.camera()).add(0.0, LIFT, 0.0);
				if (burst < 0.0) {
					mark(canvas, at, age);
					if (fall > 0.0) {
						shot(canvas, at, fall, age / Ticks.PER_SECOND);
					}
				} else {
					burst(canvas, at, burst, payload.castId() * 31 + i);
				}
			}
		});
	}

	/** 바닥의 조준점: 바깥 원, 줄어드는 안쪽 원, 십자 눈금. */
	private void mark(FxCanvas canvas, Vec3 at, double age) {
		double radius = payload.radius();
		float alpha = (float) Math.min(1.0, age / 3.0);
		double k = Math.min(1.0, age / payload.windupTicks());
		GroundRingShape.draw(canvas, at, radius - RING_WIDTH / 2.0, RING_WIDTH, PINK, alpha);
		GroundRingShape.draw(canvas, at, radius * (1.0 - 0.75 * k), RING_WIDTH * 0.6, LIGHT_PINK, alpha * 0.9f);
		int near = FxCanvas.argb(PINK, alpha);
		for (int i = 0; i < 4; i++) {
			double angle = Math.PI / 2.0 * i;
			Vec3 along = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
			Vec3 side = new Vec3(-along.z, 0.0, along.x).scale(0.06);
			Vec3 from = at.add(along.scale(radius * 0.25));
			Vec3 to = at.add(along.scale(radius * 0.8));
			canvas.quad(from.subtract(side), to.subtract(side), to.add(side), from.add(side), near);
		}
		disc(canvas, at, radius, FxCanvas.argb(PINK, alpha * (0.1f + 0.15f * (float) k)));
	}

	private static void disc(FxCanvas canvas, Vec3 at, double radius, int argb) {
		int segments = 32;
		for (int i = 0; i < segments; i += 2) {
			canvas.quad(at, edge(at, radius, i, segments), edge(at, radius, i + 1, segments),
					edge(at, radius, i + 2, segments), argb);
		}
	}

	private static Vec3 edge(Vec3 at, double radius, int i, int segments) {
		double angle = Math.PI * 2.0 * i / segments;
		return at.add(Math.cos(angle) * radius, 0.0, Math.sin(angle) * radius);
	}

	/** 떨어지는 탄. k = 떨어진 정도 (1에서 땅에 닿음). */
	private void shot(FxCanvas canvas, Vec3 at, double k, double seconds) {
		double height = FALL_HEIGHT * (1.0 - Math.pow(k, 1.2));
		Vec3 head = at.add(0.0, height, 0.0);
		float alpha = (float) Math.min(1.0, k * 4.0);
		beam(canvas, head, payload.radius(), alpha);
		EnergyBoltShape.draw(canvas, head, DOWN, 8.0, payload.radius() * 0.5, WHITE, PINK, LIGHT_PINK, seconds, alpha);
	}

	private static void beam(FxCanvas canvas, Vec3 bottom, double radius, float alpha) {
		LightBeamShape.draw(canvas, bottom, BEAM_LENGTH, radius * 1.1, radius * 2.4, FxCanvas.argb(PINK, alpha * 0.55f),
				FxCanvas.argb(PINK, alpha * 0.45f));
		LightBeamShape.draw(canvas, bottom, BEAM_LENGTH, radius * 0.5, radius * 1.3, FxCanvas.argb(WHITE, alpha),
				FxCanvas.argb(LIGHT_PINK, alpha * 0.8f));
	}

	/** 땅에 닿은 뒤: 빛기둥이 가늘어지며 사라지고, 고리와 빛살, 불똥이 퍼진다. */
	private void burst(FxCanvas canvas, Vec3 at, double k, int seed) {
		double radius = payload.radius();
		float alpha = (float) (1.0 - k);
		double out = 1.0 - (1.0 - k) * (1.0 - k);
		beam(canvas, at, radius * (1.0 - k), alpha);
		ImpactShape.dome(canvas, at, radius * (0.6 + 0.5 * out), WHITE, PINK, alpha * 0.8f);
		GroundRingShape.draw(canvas, at, radius * (0.5 + 0.9 * out), 0.35 * (1.0 - 0.6 * k), PINK, alpha);
		ImpactShape.rays(canvas, at, radius * 0.3, radius * (0.9 + 0.7 * out), 16, seed, LIGHT_PINK, alpha);
		ImpactShape.sparks(canvas, at, 7.0, 18, seed, k * BURST_TICKS / Ticks.PER_SECOND, PINK, WHITE, alpha);
	}
}

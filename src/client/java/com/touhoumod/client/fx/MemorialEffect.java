package com.touhoumod.client.fx;

import com.touhoumod.client.fx.shape.EnergyBoltShape;
import com.touhoumod.client.fx.shape.GlowOrbShape;
import com.touhoumod.client.fx.shape.GroundRingShape;
import com.touhoumod.client.fx.shape.ImpactShape;
import com.touhoumod.client.fx.shape.LightBeamShape;
import com.touhoumod.client.fx.shape.SigilShape;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.network.MemorialPayload;
import com.touhoumod.util.Ticks;
import net.minecraft.world.phys.Vec3;

/**
 * 르무엔 "강제적인 추모": 적의 발밑에 찍힌 분홍 문양과, 하늘에 열린 문양에서 수직으로 떨어지는 큰 탄 (가운데는 하얗고 겉은 분홍).
 * 탄은 서버가 데미지를 주는 틱에 정확히 땅에 닿는다.
 */
final class MemorialEffect extends ClientEffect {
	private static final int PINK = 0xFF5FB0;
	private static final int LIGHT_PINK = 0xFFC0E4;
	private static final int WHITE = 0xFFFFFF;
	private static final Vec3 DOWN = new Vec3(0.0, -1.0, 0.0);
	/** 탄이 떨어지는 시간 (틱), 떨어지기 시작하는 높이, 땅에 닿은 순간 솟는 빛기둥의 길이 (블록). */
	private static final double FALL_TICKS = 10.0;
	private static final double FALL_HEIGHT = 23.0;
	private static final double BEAM_LENGTH = 30.0;
	/** 땅에 닿은 뒤 퍼지며 사라지는 시간 (틱). */
	private static final int BURST_TICKS = 24;
	private static final double RING_WIDTH = 0.16;
	/** 카메라에 이보다 가까운(블록²) 조각은 화면을 가리므로 그리지 않는다. */
	private static final double NEAR_SQR = 3.0;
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
					mark(canvas, at, age, payload.castId() * 31 + i);
					gate(canvas, at, age, payload.castId() * 31 + i);
					if (fall > 0.0) {
						shot(canvas, at, fall, age / Ticks.PER_SECOND);
					}
				} else {
					burst(canvas, at, burst, payload.castId() * 31 + i);
				}
			}
		});
	}

	/** 바닥의 조준점: 바깥 원(실제로 맞는 범위), 도는 별 문양, 줄어드는 원, 안으로 모여드는 수정 조각, 피어오르는 빛. */
	private void mark(FxCanvas canvas, Vec3 at, double age, int seed) {
		double radius = payload.radius();
		float alpha = (float) Math.min(1.0, age / 3.0);
		double k = Math.min(1.0, age / payload.windupTicks());
		double open = 1.0 - Math.pow(1.0 - Math.min(1.0, age / 6.0), 3.0);
		double turn = age * 0.06 + (1.0 - open) * 2.0;
		disc(canvas, at, radius, FxCanvas.argb(PINK, alpha * (0.1f + 0.2f * (float) k)));
		GroundRingShape.draw(canvas, at, radius - RING_WIDTH / 2.0, RING_WIDTH * 3.5, PINK, alpha * 0.4f);
		GroundRingShape.draw(canvas, at, radius - RING_WIDTH / 2.0, RING_WIDTH, LIGHT_PINK, alpha);
		GroundRingShape.draw(canvas, at, radius * 0.82, RING_WIDTH * 0.5, PINK, alpha * 0.9f);
		GroundRingShape.draw(canvas, at, radius * (0.82 - 0.66 * k), RING_WIDTH * 0.7, WHITE, alpha * 0.9f);
		SigilShape.star(canvas, at, SigilShape.X, SigilShape.Z, radius * 0.8 * open, 8, 3, turn, 0.045, LIGHT_PINK,
				alpha * 0.85f);
		SigilShape.star(canvas, at, SigilShape.X, SigilShape.Z, radius * 0.42 * open, 4, 1, -turn * 1.6, 0.05, PINK, alpha);
		for (int i = 0; i < 8; i++) {
			Vec3 along = SigilShape.direction(SigilShape.X, SigilShape.Z, -turn * 0.7 + Math.PI / 4.0 * i);
			Vec3 side = new Vec3(-along.z, 0.0, along.x);
			boolean big = i % 2 == 0;
			double length = radius * (big ? 0.34 : 0.18);
			Vec3 tip = at.add(along.scale(radius * (1.0 - 0.3 * k)));
			SigilShape.crystal(canvas, tip, along.scale(-1.0), side, length, big ? 0.2 : 0.12, WHITE, PINK, alpha);
		}
		ImpactShape.motes(canvas, at, radius, 14, seed, age / Ticks.PER_SECOND, LIGHT_PINK, WHITE, alpha * 0.8f);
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

	/** 탄이 나오는 하늘의 문양. 먼저 열리며 빛을 빨아들이고, 탄이 떠난 뒤 퍼지며 사라진다. */
	private void gate(FxCanvas canvas, Vec3 ground, double age, int seed) {
		double left = payload.windupTicks() - FALL_TICKS;
		double open = Math.clamp((age - 2.0) / Math.max(1.0, left - 2.0), 0.0, 1.0);
		double gone = Math.clamp((age - left - 3.0) / (FALL_TICKS - 1.0), 0.0, 1.0);
		float alpha = (float) (Math.min(1.0, open * 2.0) * (1.0 - gone));
		if (alpha <= 0f) {
			return;
		}
		Vec3 at = ground.add(0.0, FALL_HEIGHT, 0.0);
		double radius = payload.radius() * (0.4 + 0.9 * (1.0 - Math.pow(1.0 - open, 2.0)) + 0.5 * gone);
		double turn = age * 0.09;
		GroundRingShape.draw(canvas, at, radius, 0.9, PINK, alpha * 0.5f);
		GroundRingShape.draw(canvas, at, radius, 0.22, WHITE, alpha);
		GroundRingShape.draw(canvas, at, radius * 1.35, 0.14, LIGHT_PINK, alpha * 0.8f);
		SigilShape.star(canvas, at, SigilShape.X, SigilShape.Z, radius, 8, 3, turn, 0.12, LIGHT_PINK, alpha);
		for (int i = 0; i < 8; i++) {
			Vec3 along = SigilShape.direction(SigilShape.X, SigilShape.Z, -turn + Math.PI / 4.0 * i);
			SigilShape.crystal(canvas, at.add(along.scale(radius * 1.15)), along, new Vec3(-along.z, 0.0, along.x),
					radius * 0.55, 0.4, WHITE, PINK, alpha);
		}
		if (age < left + 1.0) {
			ImpactShape.gather(canvas, at, radius * 1.8, 20, seed, age / Ticks.PER_SECOND, PINK, WHITE, alpha);
			GlowOrbShape.draw(canvas, at, radius * 0.35 * open, radius * 1.1 * open, WHITE, PINK, alpha);
		}
	}

	/** 떨어지는 탄. k = 떨어진 정도 (1에서 땅에 닿음). */
	private void shot(FxCanvas canvas, Vec3 at, double k, double seconds) {
		double height = FALL_HEIGHT * (1.0 - Math.pow(k, 1.2));
		double radius = payload.radius();
		Vec3 head = at.add(0.0, height, 0.0);
		float alpha = (float) Math.min(1.0, k * 4.0);
		beam(canvas, head, Math.max(0.5, FALL_HEIGHT - height), radius, alpha);
		for (int i = 0; i < 6; i++) { // 탄이 지나간 자리에 퍼지는 충격파 고리
			double behind = 1.2 + i * 3.0;
			if (height + behind < FALL_HEIGHT) {
				float fade = alpha * (1.0f - i / 6.0f);
				GroundRingShape.draw(canvas, head.add(0.0, behind, 0.0), radius * (0.7 + 0.22 * i), 0.5, PINK, fade * 0.5f);
				GroundRingShape.draw(canvas, head.add(0.0, behind, 0.0), radius * (0.7 + 0.22 * i), 0.14, WHITE, fade * 0.9f);
			}
		}
		EnergyBoltShape.draw(canvas, head, DOWN, 10.0, radius * 0.6, WHITE, PINK, LIGHT_PINK, seconds, alpha);
		for (int i = 0; i < 8; i++) { // 탄을 감싸고 도는 수정 조각
			double angle = seconds * 11.0 + Math.PI / 4.0 * i;
			Vec3 around = SigilShape.direction(SigilShape.X, SigilShape.Z, angle);
			Vec3 center = head.add(around.scale(radius * (i % 2 == 0 ? 0.85 : 1.15))).add(0.0, i % 2 == 0 ? 0.5 : 1.7, 0.0);
			SigilShape.floatingCrystal(canvas, center, DOWN.add(around.scale(-0.25)).normalize(), 1.5, 0.28, WHITE, PINK,
					alpha);
		}
		Vec3 nose = head.add(0.0, 0.3, 0.0);
		SigilShape.floatingCrystal(canvas, nose, DOWN, 3.2, 0.9, WHITE, LIGHT_PINK, alpha); // 뾰족한 머리
	}

	private static void beam(FxCanvas canvas, Vec3 bottom, double length, double radius, float alpha) {
		LightBeamShape.draw(canvas, bottom, length, radius * 1.1, radius * 2.6, FxCanvas.argb(PINK, alpha * 0.55f),
				FxCanvas.argb(PINK, alpha * 0.45f));
		LightBeamShape.draw(canvas, bottom, length, radius * 0.5, radius * 1.3, FxCanvas.argb(WHITE, alpha),
				FxCanvas.argb(LIGHT_PINK, alpha * 0.8f));
	}

	/** 땅에 닿은 뒤: 섬광과 빛기둥, 잇달아 퍼지는 고리, 솟구치는 수정 조각과 불똥, 땅에 남아 사그라드는 문양. */
	private void burst(FxCanvas canvas, Vec3 at, double k, int seed) {
		double radius = payload.radius();
		double seconds = k * BURST_TICKS / Ticks.PER_SECOND;
		float alpha = (float) (1.0 - k);
		double out = 1.0 - Math.pow(1.0 - k, 3.0);
		double quick = Math.min(1.0, k * 2.2);

		disc(canvas, at, radius, FxCanvas.argb(PINK, alpha * 0.3f));
		SigilShape.star(canvas, at, SigilShape.X, SigilShape.Z, radius, 8, 3, 1.2 + k, 0.09 * alpha, WHITE, alpha);
		SigilShape.star(canvas, at, SigilShape.X, SigilShape.Z, radius * 1.5 * out, 4, 1, -k, 0.08, LIGHT_PINK, alpha * 0.8f);
		if (quick < 1.0) {
			float flash = (float) (1.0 - quick);
			beam(canvas, at, BEAM_LENGTH, radius * (1.0 - quick), flash);
			GlowOrbShape.draw(canvas, at.add(0.0, 0.8, 0.0), radius * 0.5 * flash, radius * (1.2 + quick), WHITE, LIGHT_PINK,
					flash * 0.8f);
		}
		ImpactShape.dome(canvas, at, radius * (0.6 + 0.6 * out), WHITE, PINK, alpha * 0.6f);
		ImpactShape.dome(canvas, at, radius * (0.3 + 1.3 * out), PINK, LIGHT_PINK, alpha * 0.35f);
		for (int i = 0; i < 3; i++) { // 잇달아 퍼지는 충격파
			double wave = Math.clamp((k - i * 0.14) / 0.6, 0.0, 1.0);
			if (wave > 0.0 && wave < 1.0) {
				double reach = radius * (0.4 + (1.7 - 0.25 * i) * (1.0 - Math.pow(1.0 - wave, 2.0)));
				float fade = (float) (1.0 - wave);
				GroundRingShape.draw(canvas, at.add(0.0, 0.03 * i, 0.0), reach, 0.8, PINK, fade * 0.7f);
				GroundRingShape.draw(canvas, at.add(0.0, 0.03 * i, 0.0), reach, 0.2, WHITE, fade);
			}
		}
		ImpactShape.rays(canvas, at, radius * 0.3, radius * (0.9 + 1.0 * out), 22, seed, LIGHT_PINK, alpha);
		for (int i = 0; i < 16; i++) { // 깨진 유리처럼 솟구쳤다 떨어지는 조각
			double angle = Math.PI * 2.0 * (i + random(seed, i)) / 16.0;
			double speed = 2.5 + 4.5 * random(seed, i + 50);
			double rise = 5.0 + 6.0 * random(seed, i + 90);
			Vec3 around = SigilShape.direction(SigilShape.X, SigilShape.Z, angle);
			Vec3 center = at.add(around.scale(0.5 + speed * seconds)).add(0.0, rise * seconds - 7.0 * seconds * seconds, 0.0);
			if (center.y > at.y && center.lengthSqr() > NEAR_SQR) {
				double spin = seconds * (6.0 + 8.0 * random(seed, i + 130)) + angle;
				Vec3 along = around.scale(Math.sin(spin)).add(0.0, Math.cos(spin), 0.0);
				SigilShape.floatingCrystal(canvas, center, along, 0.35 + 0.55 * random(seed, i + 170), 0.16, WHITE, PINK, alpha);
			}
		}
		ImpactShape.sparks(canvas, at, 8.0, 34, seed, seconds, PINK, WHITE, alpha);
		ImpactShape.motes(canvas, at, radius * 1.2, 20, seed, seconds, LIGHT_PINK, WHITE, alpha);
	}

	private static double random(int seed, int index) {
		double v = Math.sin(seed * 91.17 + index * 47.53) * 24634.6345;
		return v - Math.floor(v);
	}
}

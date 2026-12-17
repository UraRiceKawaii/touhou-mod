package com.touhoumod.client.fx;

import com.touhoumod.client.fx.shape.GlowOrbShape;
import com.touhoumod.client.fx.shape.GroundRingShape;
import com.touhoumod.client.fx.shape.LightBeamShape;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.network.BurstCastPayload;
import com.touhoumod.skill.fx.BurstVisual;
import net.minecraft.world.phys.Vec3;

/**
 * 크게 퍼지는 빛 ({@link BurstVisual}): 발밑에서 빛 고리가 차례로 바깥으로 퍼지며 옅어지고,
 * 몸 가운데 빛 덩어리가 번쩍 커졌다가 사라지며, 빛기둥이 잠깐 솟았다 가늘어진다. 시전자 화면에서는 반투명.
 */
final class BurstEffect extends ClientEffect {
	private final BurstVisual visual;
	private final Vec3 feet;
	private final double height;

	BurstEffect(BurstCastPayload payload, BurstVisual visual, boolean viewedByCaster) {
		super(payload.castId(), viewedByCaster);
		this.visual = visual;
		this.feet = payload.feet();
		this.height = payload.height();
	}

	@Override
	public int durationTicks() {
		return visual.totalTicks();
	}

	@Override
	public void render(FxFrame frame, double age) {
		float alphaMul = viewedByCaster() ? visual.casterAlpha() : 1f;
		Vec3 ground = feet.add(0.0, 0.08, 0.0).subtract(frame.camera());

		// 퍼지는 고리: 처음엔 빠르게, 끝으로 갈수록 느리게 퍼지며 옅어진다
		for (int i = 0; i < visual.rings(); i++) {
			double local = age - i * visual.ringStagger();
			if (local < 0.0 || local >= visual.durationTicks()) {
				continue;
			}
			double t = local / visual.durationTicks();
			double eased = 1.0 - Math.pow(1.0 - t, 3.0);
			double radius = visual.ringRadius() * eased;
			float alpha = alphaMul * (float) (1.0 - t) * (i == 0 ? 0.9f : 0.6f);
			double width = visual.ringWidth() * (0.6 + 0.8 * t);
			frame.draw(FxLayer.GLOW, canvas -> {
				GroundRingShape.draw(canvas, ground, radius, width * 2.5, visual.glowColor(), alpha * 0.45f);
				GroundRingShape.draw(canvas, ground, radius, width, visual.coreColor(), alpha);
			});
		}

		// 몸 가운데 빛 덩어리: 짧게 커졌다가 서서히 사라짐
		double orbLife = visual.durationTicks() * 0.6;
		if (age < orbLife && visual.orbRadius() > 0.0) {
			double t = age / orbLife;
			double grow = Math.min(1.0, t * 4.0);
			double core = visual.orbRadius() * (0.3 + 0.7 * grow);
			float alpha = alphaMul * (float) (1.0 - t);
			Vec3 center = feet.add(0.0, height * 0.55, 0.0).subtract(frame.camera());
			frame.draw(FxLayer.GLOW, canvas -> GlowOrbShape.draw(canvas, center, core, core * 2.6,
					visual.coreColor(), visual.glowColor(), alpha));
		}

		// 빛기둥: 솟았다가 가늘어지며 사라짐
		if (visual.columnHeight() > 0.0 && age < visual.durationTicks()) {
			double t = age / visual.durationTicks();
			float alpha = alphaMul * (float) (1.0 - t);
			double rise = visual.columnHeight() * Math.min(1.0, t * 5.0);
			double width = visual.columnWidth() * (1.0 - t * 0.7);
			frame.draw(FxLayer.GLOW, canvas -> LightBeamShape.draw(canvas, ground, rise, width * 0.4, width,
					FxCanvas.argb(visual.coreColor(), alpha), FxCanvas.argb(visual.glowColor(), alpha * 0.6f)));
		}
	}
}

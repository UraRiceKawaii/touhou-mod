package com.touhoumod.client.fx;

import com.touhoumod.client.fx.shape.GroundRingShape;
import com.touhoumod.client.fx.shape.LightBeamShape;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.cutscene.CutsceneDirector;
import com.touhoumod.network.LeapMarkPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * 도약 공격(호시노 "집중 돌파")이 떨어질 자리 표시: 범위 테두리, 착륙 순간에 맞춰 좁아지는 고리, 가운데 빛기둥.
 * 준비를 시작할 때부터 착륙까지 모두에게 보이고, 착륙하면 고리가 퍼지며 사라진다.
 */
final class LeapMarkEffect extends ClientEffect {
	private static final int RGB = 0xFF5A78;
	private static final int BRIGHT_RGB = 0xFFD0DA;
	private static final double LIFT = 0.04;
	private static final int WAVE_TICKS = 8;

	private final int ownerId;
	private final Vec3 landing;
	private final double radius;
	private final int ticks;

	LeapMarkEffect(LeapMarkPayload payload, boolean viewedByCaster) {
		super(payload.castId(), viewedByCaster);
		this.ownerId = payload.casterId();
		this.landing = payload.landing();
		this.radius = payload.radius();
		this.ticks = Math.max(1, payload.ticks());
	}

	@Override
	public int durationTicks() {
		return ticks + WAVE_TICKS;
	}

	/** 컷신에서 떨어지는 시전자 뒤로 남는 빛줄기 (시전자 화면만). */
	private void drawFallTrail(FxCanvas canvas, FxFrame frame, double age) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || player.getId() != ownerId) {
			return;
		}
		CutsceneDirector.Body body = CutsceneDirector.body(player, (float) (age - Math.floor(age)));
		if (body == null || !body.visible()) {
			return;
		}
		Vec3 feet = body.position().subtract(frame.camera());
		for (int i = 0; i < 5; i++) {
			double angle = i * 2.0 * Math.PI / 5.0;
			LightBeamShape.draw(canvas, feet.add(Math.cos(angle) * 0.55, 0.4 + 0.35 * (i % 3), Math.sin(angle) * 0.55),
					3.5 + i % 2 * 1.5, 0.04, 0.2, FxCanvas.argb(BRIGHT_RGB, 0.7f), FxCanvas.argb(RGB, 0.35f));
		}
	}

	@Override
	public void render(FxFrame frame, double age) {
		Vec3 center = landing.add(0.0, LIFT, 0.0).subtract(frame.camera());
		frame.draw(FxLayer.GLOW, canvas -> {
			if (age >= ticks) { // 착륙 충격파
				double k = (age - ticks) / WAVE_TICKS;
				float fade = (float) (1.0 - k);
				GroundRingShape.draw(canvas, center, radius * (0.3 + 0.9 * k), 0.9, BRIGHT_RGB, fade);
				GroundRingShape.draw(canvas, center, radius * (0.2 + 0.6 * k), 0.6, RGB, fade * 0.8f);
				return;
			}
			double k = age / ticks;
			float pulse = (float) (0.75 + 0.25 * Math.sin(age * 0.9));
			GroundRingShape.draw(canvas, center, radius, 0.22, RGB, pulse);
			GroundRingShape.draw(canvas, center, radius * 0.5, radius, RGB, 0.18f);
			GroundRingShape.draw(canvas, center, radius * (1.0 - k), 0.18, BRIGHT_RGB, 0.9f);
			LightBeamShape.draw(canvas, center, 6.0, 0.08, 0.5, FxCanvas.argb(BRIGHT_RGB, 0.6f),
					FxCanvas.argb(RGB, 0.3f));
			drawFallTrail(canvas, frame, age);
		});
	}
}

package com.touhoumod.client.scope;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import net.minecraft.resources.Identifier;

/** 조준 중 화면: 정가운데의 조준경 그림과, 그 원 바깥의 어둠. 체력, 핫바 같은 다른 표시보다 아래에 그린다. */
public final class ScopeHud {
	private static final Identifier RETICLE = TouhouMod.id("hud/scope_reticle");
	/** 그림에서 원의 반지름 (그림 크기 비율, 256픽셀 중 108). */
	private static final double CIRCLE = 108.0 / 256.0;
	/** 화면의 짧은 쪽에서 원이 차지하는 비율. */
	private static final double SCREEN_PART = 0.92;
	/** 원 바깥 어둠을 만드는 사각형 수 (많을수록 둥글다). */
	private static final int SIDES = 96;
	private static final int DARK = 0xFF000000;

	private ScopeHud() {
	}

	public static void register() {
		HudRender.registerBehind(TouhouMod.id("scope"), ScopeHud::draw);
		HudRender.hideCrosshairWhen(ScopeClient::aiming);
	}

	private static void draw(HudCanvas canvas) {
		if (!ScopeClient.aiming()) {
			return;
		}
		double cx = canvas.exactWidth() / 2.0;
		double cy = canvas.exactHeight() / 2.0;
		double radius = Math.min(cx, cy) * SCREEN_PART;
		double depth = Math.hypot(cx, cy) * 1.1; // 모서리까지 덮는 두께
		double length = 2.0 * (radius + depth) * Math.tan(Math.PI / SIDES) + 1.0;
		for (int i = 0; i < SIDES; i++) {
			double angle = Math.PI * 2.0 * i / SIDES;
			double at = radius + depth / 2.0;
			canvas.rect(cx + Math.cos(angle) * at, cy + Math.sin(angle) * at, length, depth, angle + Math.PI / 2.0, DARK);
		}
		canvas.sprite(RETICLE, cx, cy, radius / CIRCLE);
	}
}

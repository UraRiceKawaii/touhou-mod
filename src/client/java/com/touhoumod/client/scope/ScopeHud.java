package com.touhoumod.client.scope;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import net.minecraft.resources.Identifier;

/** 조준 중 화면: 정가운데의 조준경 그림. 원 바깥은 {@link #BLUR}가 흐리게 한다. 체력, 핫바 같은 다른 표시보다 아래에 그린다. */
public final class ScopeHud {
	private static final Identifier RETICLE = TouhouMod.id("hud/scope_reticle");
	/** 그림에서 원의 반지름 (그림 크기 비율, 256픽셀 중 108). */
	private static final double CIRCLE = 108.0 / 256.0;
	/** 바깥으로 갈수록 세상을 서서히 흐리게 하는 화면 효과 ({@code GameRendererMixin}이 조준 중에 켠다). */
	public static final Identifier BLUR = TouhouMod.id("scope_blur");
	/** 화면의 짧은 쪽에서 원이 차지하는 비율. {@code shaders/post/scope_blur.fsh}와 같아야 한다. */
	private static final double SCREEN_PART = 0.92;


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

		canvas.sprite(RETICLE, cx, cy, radius / CIRCLE);
	}
}

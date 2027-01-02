package com.touhoumod.client.scope;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import net.minecraft.resources.Identifier;

/** 조준 중 화면: 정가운데의 조준경 그림. 원 바깥은 {@link #BLUR}가 흐리게 한다. 체력, 핫바 같은 다른 표시보다 아래에 그린다. */
public final class ScopeHud {
	private static final Identifier RETICLE = TouhouMod.id("textures/gui/scope_reticle.png");
	/** 그림에서 원의 반지름 (그림 크기 비율). */
	private static final double CIRCLE = 108.0 / 256.0;
	/** 바깥으로 갈수록 세상을 서서히 흐리게 하는 화면 효과 ({@code GameRendererMixin}이 조준 중에 켠다). */
	public static final Identifier BLUR = TouhouMod.id("scope_blur");
	/** 화면의 짧은 쪽에서 원이 차지하는 비율. {@code shaders/post/scope_blur.fsh}와 같아야 한다. */
	private static final double SCREEN_PART = 0.92;

	// ===================== 다음 발사까지 남은 시간 막대 (크기는 원의 반지름 비율) =====================

	/** 가운데 조준점에서 아래로 떨어진 거리, 막대 길이. */
	private static final double BAR_DOWN = 0.39;
	private static final double BAR_LENGTH = 0.42;
	/** 막대 굵기 (GUI 픽셀). */
	private static final double BAR_THICKNESS = 1.5;
	private static final int BAR_BACKGROUND = 0x903A1030;
	private static final int BAR_FILL = 0xE0FFB8DC;
	/** 다 찼을 때 밝아지는 색 (흰색)과 둘레 빛. */
	private static final int READY_RGB = 0xFFFFFF;
	private static final int READY_GLOW_RGB = 0xFF7CC0;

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

		canvas.image(RETICLE, cx, cy, radius / CIRCLE);
		drawWait(canvas, cx, cy + radius * BAR_DOWN, radius * BAR_LENGTH);
	}

	/** 왼쪽부터 차오르고, 다 차면(쏠 수 있는 순간) 잠깐 밝아졌다가 사라진다. */
	private static void drawWait(HudCanvas canvas, double cx, double y, double length) {
		double left = ShotWait.left();
		if (left > 0.0) {
			double filled = length * (1.0 - left);
			canvas.rect(cx, y, length + 2.0, BAR_THICKNESS + 2.0, 0.0, BAR_BACKGROUND);
			if (filled > 0.0) {
				canvas.rect(cx - (length - filled) / 2.0, y, filled, BAR_THICKNESS, 0.0, BAR_FILL);
			}
			return;
		}
		double flash = ShotWait.flash();
		if (flash > 0.0) {
			canvas.rect(cx, y, length + 6.0, BAR_THICKNESS + 5.0, 0.0, alpha(0.45 * flash) | READY_GLOW_RGB);
			canvas.rect(cx, y, length + 2.0, BAR_THICKNESS + 1.0, 0.0, alpha(flash) | READY_RGB);
		}
	}

	private static int alpha(double alpha) {
		return (int) Math.round(255.0 * alpha) << 24;
	}
}

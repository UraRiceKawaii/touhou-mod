package com.touhoumod.client.breakthrough;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** 집중 돌파로 떠 있는 동안 화면 가운데 아래쪽: 착륙 지점을 움직일 수 있는 남은 시간과 바로 착륙하는 방법. */
public final class BreakthroughHud {
	private static final int BAR_WIDTH = 160;
	private static final int BAR_HEIGHT = 5;
	/** 화면 아래에서 바 아래쪽까지의 거리 (핫바와 액션바 글자 위). */
	private static final int BOTTOM = 84;
	private static final float TEXT_SCALE = 1.5f;
	private static final int PINK = 0xFFFF6FA5;
	private static final int URGENT = 0xFFFF2F6E;
	private static final double URGENT_SECONDS = 1.0;

	private BreakthroughHud() {
	}

	public static void register() {
		HudRender.register(TouhouMod.id("breakthrough"), BreakthroughHud::draw);
	}

	private static void draw(HudCanvas canvas) {
		double left = BreakthroughClient.secondsLeft(canvas.partialTick());
		if (left < 0.0) {
			return;
		}
		int color = left <= URGENT_SECONDS ? URGENT : PINK;
		int x0 = canvas.width() / 2 - BAR_WIDTH / 2;
		int y1 = canvas.height() - BOTTOM;
		int y0 = y1 - BAR_HEIGHT;
		canvas.fill(x0 - 1, y0 - 1, x0 + BAR_WIDTH + 1, y1 + 1, 0xFFFFFFFF);
		canvas.fill(x0, y0, x0 + BAR_WIDTH, y1, 0xC0301820);
		int filled = (int) Math.round(BAR_WIDTH * left / BreakthroughClient.airSeconds());
		canvas.fill(x0, y0, x0 + filled, y1, color);

		String time = Component.translatable("hud.touhoumod.breakthrough.time",
				String.format(Locale.ROOT, "%.1f", left)).getString();
		canvas.scaledCenteredText(time, canvas.width() / 2, y0 - 4 - Math.round(canvas.lineHeight() * TEXT_SCALE),
				TEXT_SCALE, left <= URGENT_SECONDS ? URGENT : 0xFFFFFFFF);
		canvas.centeredText(Component.translatable("hud.touhoumod.breakthrough.hint").getString(), canvas.width() / 2,
				y1 + 4, 0xFFFFD7E5);
	}
}

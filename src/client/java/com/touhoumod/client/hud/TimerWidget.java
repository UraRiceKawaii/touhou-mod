package com.touhoumod.client.hud;

import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.match.Match;
import com.touhoumod.match.MatchConfig;

/** 남은 게임 시간 (m:ss). 게임 중이 아니면 숨는다. 마지막 {@link MatchConfig#WARNING_SECONDS}초는 빨간색. */
final class TimerWidget implements HudWidget {
	private static final int HEIGHT = 18;
	private static final int PADDING = 4;

	@Override
	public int width(HudCanvas canvas) {
		return MatchClientState.running() ? canvas.textWidth("0:00") + PADDING * 2 : 0;
	}

	@Override
	public int height(HudCanvas canvas) {
		return HEIGHT;
	}

	@Override
	public void draw(HudCanvas canvas, int x, int y) {
		int ticks = MatchClientState.remainingTicks();
		int w = width(canvas);
		boolean warning = ticks <= MatchConfig.WARNING_SECONDS * 20;
		canvas.fill(x, y, x + w, y + HEIGHT, 0xC0101010);
		canvas.centeredText(Match.format(ticks), x + w / 2, y + (HEIGHT - canvas.lineHeight()) / 2 + 1,
				warning ? 0xFFFF5050 : 0xFFFFFFFF);
	}
}

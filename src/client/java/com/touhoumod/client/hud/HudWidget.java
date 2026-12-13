package com.touhoumod.client.hud;

import com.touhoumod.client.render.HudCanvas;

/**
 * 점령전 현황판({@link MatchHud})의 한 칸. 현황판은 칸들을 가로로 이어 붙여 화면 위쪽 가운데에 놓는다.
 * 점수, 제한 시간 같은 새 표시는 이 인터페이스를 구현해서 {@link MatchHud}의 칸 목록에 넣으면 된다.
 */
public interface HudWidget {
	/** 이 칸의 너비 (GUI 좌표). 0이면 그리지 않고 자리도 차지하지 않는다. */
	int width(HudCanvas canvas);

	/** 이 칸의 높이 (GUI 좌표). 현황판 높이는 가장 높은 칸에 맞춰지고, 칸은 위쪽에 맞춰 그려진다. */
	int height(HudCanvas canvas);

	/** (x, y)를 왼쪽 위로 해서 그린다. */
	void draw(HudCanvas canvas, int x, int y);
}

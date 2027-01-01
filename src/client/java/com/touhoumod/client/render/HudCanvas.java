package com.touhoumod.client.render;

import net.minecraft.resources.Identifier;

/**
 * 화면(HUD)에 그리는 붓. HUD 코드는 이 인터페이스만 쓰므로 마인크래프트 화면 그리기 API가 바뀌어도 손댈 필요가 없다.
 * 실제 구현은 {@link HudRender}에 있다. 좌표는 GUI 좌표(화면 크기 설정이 반영된 픽셀)이고, 색은 0xAARRGGBB.
 */
public interface HudCanvas {
	/** 화면 너비, 높이 (GUI 좌표). */
	int width();

	int height();

	/** 반올림하지 않은 화면 너비, 높이 (GUI 좌표). 반으로 나누면 카메라가 보는 정가운데다 (조준경). */
	double exactWidth();

	double exactHeight();

	/** 지난 틱에서 다음 틱까지 진행된 비율 (0~1). */
	float partialTick();

	/** 사각형 채우기 (x0, y0 포함 ~ x1, y1 미포함). */
	void fill(int x0, int y0, int x1, int y1, int argb);

	/**
	 * 회전한 사각형 (소수 좌표 가능: 조준점처럼 작고 가는 모양). (cx, cy) = 가운데, length = 가로, thickness = 세로,
	 * angle = 회전 (라디안, 화면 y가 아래쪽이라 +가 시계 방향).
	 */
	void rect(double cx, double cy, double length, double thickness, double angle, int argb);

	/**
	 * 바닐라 평타 공격 게이지 (조준점 밑 작은 막대, 비디오 설정의 공격 표시가 "조준점"일 때만 그림). 바닐라 조준점을
	 * 대신 그릴 때 게이지가 사라지지 않게 쓴다. y = 게이지 위쪽 끝 (바닐라는 화면 가운데 + 9).
	 */
	void attackIndicator(int y);

	/** 글자 (왼쪽 위 기준, 그림자 포함). */
	void text(String text, int x, int y, int argb);

	/** 글자 너비. */
	int textWidth(String text);

	/** 글자 높이. */
	int lineHeight();

	/** 크게(작게) 키운 가운데 정렬 글자. (cx, y) = 키운 글자의 가운데 위. */
	void scaledCenteredText(String text, int cx, int y, float scale, int argb);

	/**
	 * GUI 그림 모음의 그림 하나를 그린다 (크기에 맞게 늘이거나 줄임).
	 * sprite = {@code assets/<네임스페이스>/textures/gui/sprites/<경로>.png}의 &lt;네임스페이스&gt;:&lt;경로&gt;.
	 */
	void sprite(Identifier sprite, int x, int y, int width, int height);

	/**
	 * 그림 파일 하나를 (cx, cy)에 가운데를 정확히 맞춰 한 변 size의 정사각형으로 그린다 (소수 좌표 가능). 그림 모음에 넣기에는 큰 그림용.
	 * texture = {@code assets/<네임스페이스>/<경로>}의 &lt;네임스페이스&gt;:&lt;경로&gt; (.png 포함).
	 */
	void image(Identifier texture, double cx, double cy, double size);

	/** 마우스 위치 (GUI 좌표). 커서가 보이지 않을 때(채팅, 인벤토리 등 창이 없을 때)는 null. */
	Cursor cursor();

	/** 마우스 위치 (GUI 좌표). */
	record Cursor(int x, int y) {
	}

	/** 한 줄 글자와 색 (말풍선 등). rgb = 0xRRGGBB. */
	record TextLine(String text, int rgb) {
	}

	/** 마우스 말풍선 (x, y = 마우스 위치). 이번 프레임의 다른 그림 위에 그려진다. 여러 번 부르면 마지막 것만 보인다. */
	void tooltip(java.util.List<TextLine> lines, int x, int y);

	/** 가운데 정렬 글자 (x = 가운데). */
	default void centeredText(String text, int x, int y, int argb) {
		text(text, x - textWidth(text) / 2, y, argb);
	}

	/** 사각형 테두리 (굵기 1). */
	default void outline(int x0, int y0, int x1, int y1, int argb) {
		fill(x0, y0, x1, y0 + 1, argb);
		fill(x0, y1 - 1, x1, y1, argb);
		fill(x0, y0 + 1, x0 + 1, y1 - 1, argb);
		fill(x1 - 1, y0 + 1, x1, y1 - 1, argb);
	}
}

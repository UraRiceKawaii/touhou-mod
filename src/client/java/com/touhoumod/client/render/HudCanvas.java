package com.touhoumod.client.render;

/**
 * 화면(HUD)에 그리는 붓. HUD 코드는 이 인터페이스만 쓰므로 마인크래프트 화면 그리기 API가 바뀌어도 손댈 필요가 없다.
 * 실제 구현은 {@link HudRender}에 있다. 좌표는 GUI 좌표(화면 크기 설정이 반영된 픽셀)이고, 색은 0xAARRGGBB.
 */
public interface HudCanvas {
	/** 화면 너비, 높이 (GUI 좌표). */
	int width();

	int height();

	/** 지난 틱에서 다음 틱까지 진행된 비율 (0~1). */
	float partialTick();

	/** 사각형 채우기 (x0, y0 포함 ~ x1, y1 미포함). */
	void fill(int x0, int y0, int x1, int y1, int argb);

	/** 글자 (왼쪽 위 기준, 그림자 포함). */
	void text(String text, int x, int y, int argb);

	/** 글자 너비. */
	int textWidth(String text);

	/** 글자 높이. */
	int lineHeight();

	/** 크게(작게) 키운 가운데 정렬 글자. (cx, y) = 키운 글자의 가운데 위. */
	void scaledCenteredText(String text, int cx, int y, float scale, int argb);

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

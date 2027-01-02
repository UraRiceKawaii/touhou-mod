package com.touhoumod.client.cutscene;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;

/**
 * 궁극기 카메라 연출 중 화면 표시: 위아래 얇은 검은 띠, 화면 가운데 아래쪽의 큰 궁극기 이름.
 * 발사 순간(1인칭 복귀)에 함께 사라진다. 연출 중에는 조준점도 숨긴다.
 */
public final class CutsceneHud {
	/** 검은 띠 두께 (화면 높이 비율). */
	private static final float BAR_RATIO = 0.07f;
	/** 띠가 들어오는 시간 (틱). */
	private static final float BAR_IN_TICKS = 5f;
	/** 이름이 나타나기 시작하는 시간, 나타나는 데 걸리는 시간 (틱). */
	private static final float TITLE_DELAY_TICKS = 2f;
	private static final float TITLE_IN_TICKS = 6f;
	/** 이름 글자 크기 (나타나며 조금 큰 크기에서 이 크기로 줄어든다). */
	private static final float TITLE_SCALE = 3.0f;
	private static final float TITLE_START_SCALE = 3.6f;
	/** 이름과 아래 띠 사이 간격. */
	private static final int TITLE_GAP = 10;
	private static final int TITLE_RGB = 0xFFFFFF;
	private static final int ACCENT_RGB = 0xFFE066;

	private CutsceneHud() {
	}

	public static void register() {
		HudRender.register(TouhouMod.id("cutscene"), CutsceneHud::draw);
		HudRender.hideCrosshairWhen(CameraControl::isDetached);
	}

	private static void draw(HudCanvas canvas) {
		CutsceneDirector.HudState state = CutsceneDirector.hud(canvas.partialTick());
		if (state == null) {
			return;
		}
		int width = canvas.width();
		int height = canvas.height();

		float barIn = smooth((float) (state.age() / BAR_IN_TICKS));
		int bar = Math.round(height * BAR_RATIO * barIn);
		if (bar > 0) {
			canvas.fill(0, 0, width, bar, 0xFF000000);
			canvas.fill(0, height - bar, width, height, 0xFF000000);
		}

		float titleIn = smooth((float) ((state.age() - TITLE_DELAY_TICKS) / TITLE_IN_TICKS));
		drawTitle(canvas, state.title().getString(), titleIn, 1f, height - Math.round(height * BAR_RATIO));
	}

	/**
	 * 궁극기 이름: 화면 가운데 아래쪽에 크게, 아래에 양옆으로 펼쳐지는 금색 선. 컷신과 공통 이름 표시({@link UltimateTitleHud})가 같이 쓴다.
	 *
	 * @param titleIn 나타난 정도 0~1 (조금 큰 크기에서 줄어들며 나타남)
	 * @param fade    전체 투명도 0~1 (사라질 때)
	 * @param bottom  이 높이(GUI 픽셀) 위에 놓는다
	 */
	static void drawTitle(HudCanvas canvas, String title, float titleIn, float fade, int bottom) {
		if (titleIn <= 0.02f || fade <= 0.02f || title.isEmpty()) { // 이름이 없으면 이어지는 장면
			return;
		}
		int width = canvas.width();
		float scale = TITLE_START_SCALE + (TITLE_SCALE - TITLE_START_SCALE) * titleIn;
		int textHeight = Math.round(canvas.lineHeight() * scale);
		int y = bottom - TITLE_GAP - textHeight;
		int alpha = Math.max(4, Math.round(255 * titleIn * fade));
		canvas.scaledCenteredText(title, width / 2, y, scale, alpha << 24 | TITLE_RGB);

		// 이름 아래 가운데에서 양옆으로 펼쳐지는 얇은 금색 선
		int lineHalf = Math.round(canvas.textWidth(title) * TITLE_SCALE * 0.5f * titleIn) + 6;
		int lineY = y + textHeight + 3;
		canvas.fill(width / 2 - lineHalf, lineY, width / 2 + lineHalf, lineY + 1,
				Math.round(200 * titleIn * fade) << 24 | ACCENT_RGB);
	}

	static float smooth(float t) {
		t = Math.max(0f, Math.min(1f, t));
		return t * t * (3f - 2f * t);
	}
}

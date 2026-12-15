package com.touhoumod.client.cutscene;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import com.touhoumod.client.zone.ZoneClientState;
import com.touhoumod.network.ZoneSyncPayload;
import com.touhoumod.team.ZoneTeam;
import net.minecraft.network.chat.Component;

/**
 * 점령 시점 중 화면 가운데 아래쪽의 큰 점령 게이지: "A 점령 중 73%" 글자와 시도 팀 색 바.
 * 진행률은 서버가 보낸 점령지 상태({@link ZoneClientState})에서 프레임마다 이어서 계산한다.
 * 점령 시점에는 검은 띠를 넣지 않는다.
 */
public final class CaptureViewHud {
	private static final int BAR_WIDTH = 182;
	private static final int BAR_HEIGHT = 7;
	/** 화면 아래에서 바 아래쪽까지의 거리 (핫바와 액션바 글자 위). */
	private static final int BOTTOM = 84;
	private static final float TEXT_SCALE = 1.5f;
	private static final int BACKGROUND = 0xB0000000;
	private static final int BORDER = 0xFF101010;

	private CaptureViewHud() {
	}

	public static void register() {
		HudRender.register(TouhouMod.id("capture_view"), CaptureViewHud::draw);
	}

	private static void draw(HudCanvas canvas) {
		int zoneId = CaptureCamera.capturingZone();
		if (zoneId < 0) {
			return;
		}
		ZoneSyncPayload.Entry zone = null;
		for (ZoneSyncPayload.Entry entry : ZoneClientState.zones()) {
			if (entry.id() == zoneId) {
				zone = entry;
				break;
			}
		}
		ZoneTeam team = zone == null ? null : ZoneTeam.fromByte(zone.capturing());
		if (team == null) {
			return;
		}
		double progress = ZoneClientState.progress(zone, canvas.partialTick());
		int percent = (int) Math.floor(progress * 100.0);
		int rgb = team.rgb();

		int x0 = canvas.width() / 2 - BAR_WIDTH / 2;
		int y1 = canvas.height() - BOTTOM;
		int y0 = y1 - BAR_HEIGHT;
		canvas.fill(x0 - 1, y0 - 1, x0 + BAR_WIDTH + 1, y1 + 1, BORDER);
		canvas.fill(x0, y0, x0 + BAR_WIDTH, y1, BACKGROUND);
		int filled = (int) Math.round(BAR_WIDTH * progress);
		if (filled > 0) {
			canvas.fill(x0, y0, x0 + filled, y1, 0xFF000000 | rgb);
			canvas.fill(x0, y0, x0 + filled, y0 + 2, 0x60FFFFFF); // 윗부분 밝게
		}

		String text = zone.name() + "  " + Component.translatable("message.touhoumod.zone.capturing", percent).getString();
		int textY = y0 - 4 - Math.round(canvas.lineHeight() * TEXT_SCALE);
		canvas.scaledCenteredText(text, canvas.width() / 2, textY, TEXT_SCALE, 0xFF000000 | brighten(rgb));
	}

	/** 글자가 어두운 배경에서도 잘 보이게 팀 색을 밝게. */
	private static int brighten(int rgb) {
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;
		return ((r + 255) / 2) << 16 | ((g + 255) / 2) << 8 | (b + 255) / 2;
	}
}

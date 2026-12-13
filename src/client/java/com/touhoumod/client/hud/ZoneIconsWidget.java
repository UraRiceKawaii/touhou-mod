package com.touhoumod.client.hud;

import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.zone.ZoneClientState;
import com.touhoumod.network.ZoneSyncPayload;
import com.touhoumod.zone.ZoneConfig;

import java.util.List;

/**
 * 점령지마다 이름(A, B, C)이 적힌 작은 아이콘과, 그 아래 바닥 확장 정도 바.
 * 아이콘 색은 소유 팀 색 (중립 회색), 점령 시도 중이면 시도 팀 색으로 깜빡인다.
 */
final class ZoneIconsWidget implements HudWidget {
	private static final int ICON_SIZE = 14;
	private static final int GAP = 3;
	private static final int BAR_GAP = 2;
	private static final int BAR_HEIGHT = 2;

	@Override
	public int width(HudCanvas canvas) {
		List<ZoneSyncPayload.Entry> zones = ZoneClientState.zones();
		int width = 0;
		for (ZoneSyncPayload.Entry zone : zones) {
			width += iconWidth(canvas, zone);
		}
		return zones.isEmpty() ? 0 : width + GAP * (zones.size() - 1);
	}

	@Override
	public int height(HudCanvas canvas) {
		return ICON_SIZE + BAR_GAP + BAR_HEIGHT;
	}

	@Override
	public void draw(HudCanvas canvas, int x, int y) {
		for (ZoneSyncPayload.Entry zone : ZoneClientState.zones()) {
			int w = iconWidth(canvas, zone);
			int rgb = ZoneClientState.displayRgb(zone, canvas.partialTick());
			canvas.fill(x, y, x + w, y + ICON_SIZE, 0xFF000000 | rgb);
			canvas.outline(x, y, x + w, y + ICON_SIZE, 0xFFFFFFFF);
			canvas.centeredText(zone.name(), x + w / 2, y + (ICON_SIZE - canvas.lineHeight()) / 2 + 1, 0xFFFFFFFF);

			// 바닥 확장 정도 (12겹 중 몇 겹)
			int barY = y + ICON_SIZE + BAR_GAP;
			canvas.fill(x, barY, x + w, barY + BAR_HEIGHT, 0xC0202020);
			int filled = (int) Math.round(w * (double) zone.rings() / ZoneConfig.ringCount());
			if (filled > 0) {
				canvas.fill(x, barY, x + filled, barY + BAR_HEIGHT, 0xFF000000 | ZoneClientState.ownerRgb(zone));
			}
			x += w + GAP;
		}
	}

	/** 아이콘 너비: 기본은 정사각형, 이름이 길면 이름에 맞춰 넓어진다. */
	private static int iconWidth(HudCanvas canvas, ZoneSyncPayload.Entry zone) {
		return Math.max(ICON_SIZE, canvas.textWidth(zone.name()) + 6);
	}
}

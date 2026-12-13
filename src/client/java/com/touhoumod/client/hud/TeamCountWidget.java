package com.touhoumod.client.hud;

import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.zone.ZoneClientState;
import com.touhoumod.network.ZoneSyncPayload;
import com.touhoumod.team.ZoneTeam;

/** 한 팀이 차지한 점령지 개수 (팀 색 상자 안의 숫자). */
final class TeamCountWidget implements HudWidget {
	private static final int SIZE = 18;

	private final ZoneTeam team;

	TeamCountWidget(ZoneTeam team) {
		this.team = team;
	}

	@Override
	public int width(HudCanvas canvas) {
		return SIZE;
	}

	@Override
	public int height(HudCanvas canvas) {
		return SIZE;
	}

	@Override
	public void draw(HudCanvas canvas, int x, int y) {
		int count = 0;
		for (ZoneSyncPayload.Entry zone : ZoneClientState.zones()) {
			if (ZoneTeam.fromByte(zone.owner()) == team) {
				count++;
			}
		}
		canvas.fill(x, y, x + SIZE, y + SIZE, 0xFF000000 | team.rgb());
		canvas.outline(x, y, x + SIZE, y + SIZE, 0xFFFFFFFF);
		canvas.centeredText(Integer.toString(count), x + SIZE / 2, y + (SIZE - canvas.lineHeight()) / 2 + 1,
				0xFFFFFFFF);
	}
}

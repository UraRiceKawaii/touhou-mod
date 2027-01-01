package com.touhoumod.client.hud;

import com.touhoumod.match.ModeState;
import com.touhoumod.TouhouMod;
import com.touhoumod.client.race.RaceClient;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import com.touhoumod.client.zone.ZoneClientState;
import com.touhoumod.team.ZoneTeam;

import java.util.ArrayList;
import java.util.List;

/**
 * 점령전 현황판: 화면 위쪽 가운데에 항상 보인다 (팀이 없는 플레이어 포함, 점령지도 게임도 없으면 숨김).
 * [블루 팀 점령지 수] [남은 시간] [점령지 아이콘 A B C ...] [레드 팀 점령지 수]
 *
 * <h2>확장</h2>
 * 칸({@link HudWidget})을 가로로 이어 붙인 한 줄이다. 점령전 점수, 제한 시간 등은
 * {@link HudWidget}을 만들어 {@link #ROW}에 원하는 위치로 넣으면 된다. 예: 가운데에 제한 시간을 넣으려면
 * 아이콘 칸 앞에 {@code new TimerWidget()}을 추가.
 */
public final class MatchHud {
	/** 화면 위쪽에서 떨어진 거리 (GUI 좌표). */
	private static final int TOP = 4;
	/** 칸 사이 간격. */
	private static final int SPACING = 6;
	/** 배경 여백. */
	private static final int PADDING = 3;
	private static final int BACKGROUND = 0x80000000;

	/** 현황판 칸 (왼쪽부터). */
	private static final List<HudWidget> ROW = new ArrayList<>(List.of(
			new TeamCountWidget(ZoneTeam.BLUE),
			new TimerWidget(),
			new ZoneIconsWidget(),
			new TeamCountWidget(ZoneTeam.RED)));

	private MatchHud() {
	}

	public static void register() {
		HudRender.register(TouhouMod.id("match_hud"), MatchHud::draw);
	}

	private static void draw(HudCanvas canvas) {
		if (ModeState.of(true).isFfa() || RaceClient.active()) {
			return; // 개인전: 개인전 현황판 (client.ffa.FfaHud), 레이싱: client.race.RaceHud
		}
		if (ZoneClientState.zones().isEmpty() && !MatchClientState.running()) {
			return;
		}
		int total = 0;
		int height = 0;
		int visible = 0;
		for (HudWidget widget : ROW) {
			int w = widget.width(canvas);
			if (w <= 0) {
				continue;
			}
			total += w;
			height = Math.max(height, widget.height(canvas));
			visible++;
		}
		if (visible == 0) {
			return;
		}
		total += SPACING * (visible - 1);
		int x = (canvas.width() - total) / 2;
		canvas.fill(x - PADDING, TOP - PADDING, x + total + PADDING, TOP + height + PADDING, BACKGROUND);
		for (HudWidget widget : ROW) {
			int w = widget.width(canvas);
			if (w <= 0) {
				continue;
			}
			widget.draw(canvas, x, TOP);
			x += w + SPACING;
		}
	}
}

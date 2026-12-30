package com.touhoumod.client.ffa;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.hud.MatchClientState;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import com.touhoumod.match.Match;
import com.touhoumod.match.MatchConfig;
import com.touhoumod.network.FfaStatePayload;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 개인전 현황판 (게임 중, 화면 위쪽 가운데): [남은 시간] [거점 A B C] [1위 이름 점수] [내 순위 점수].
 * 팀전 현황판({@code MatchHud}) 자리에 대신 뜬다. 1위가 여럿이면 "공동 1위"로 첫 사람 이름과 인원.
 */
public final class FfaHud {
	private static final int TOP = 4;
	private static final int HEIGHT = 18;
	private static final int PADDING = 3;
	private static final int SPACING = 6;
	private static final int CELL_PADDING = 5;
	private static final int BACKGROUND = 0x80000000;
	private static final int CELL = 0xC0101010;
	private static final int ICON = 13;
	private static final int GOLD = 0xFFFFD84A;
	private static final int TEXT = 0xFFFFFFFF;
	private static final int DIM = 0xFFAAAAAA;

	private FfaHud() {
	}

	public static void register() {
		HudRender.register(TouhouMod.id("ffa_hud"), FfaHud::draw);
	}

	private static void draw(HudCanvas canvas) {
		if (!FfaZoneClient.active()) {
			return;
		}
		List<FfaStatePayload.Player> players = FfaZoneClient.players();
		List<FfaStatePayload.Zone> zones = FfaZoneClient.zones();

		String time = Match.format(MatchClientState.remainingTicks());
		boolean warning = MatchClientState.remainingTicks() <= MatchConfig.WARNING_SECONDS * 20;

		List<FfaStatePayload.Player> leaders = new ArrayList<>();
		for (FfaStatePayload.Player p : players) {
			if (p.leader()) {
				leaders.add(p);
			}
		}
		String leaderText;
		if (leaders.isEmpty()) {
			leaderText = Component.translatable("hud.touhoumod.ffa.no_leader").getString();
		} else if (leaders.size() == 1) {
			leaderText = Component.translatable("hud.touhoumod.ffa.leader", leaders.get(0).name(),
					leaders.get(0).score()).getString();
		} else {
			leaderText = Component.translatable("hud.touhoumod.ffa.leaders", leaders.get(0).name(), leaders.size() - 1,
					leaders.get(0).score()).getString();
		}
		FfaStatePayload.Player me = FfaZoneClient.me();
		String meText = me == null ? null
				: Component.translatable("hud.touhoumod.ffa.me", me.rank(), players.size(), me.score()).getString();

		int wTime = canvas.textWidth("0:00") + CELL_PADDING * 2;
		int wZones = zones.isEmpty() ? 0 : zones.size() * (ICON + 2) - 2 + CELL_PADDING * 2;
		int wLeader = canvas.textWidth("♛ " + leaderText) + CELL_PADDING * 2;
		int wMe = meText == null ? 0 : canvas.textWidth(meText) + CELL_PADDING * 2;
		int total = wTime + wLeader + (wZones > 0 ? wZones + SPACING : 0) + (wMe > 0 ? wMe + SPACING : 0) + SPACING;
		int x = (canvas.width() - total) / 2;
		canvas.fill(x - PADDING, TOP - PADDING, x + total + PADDING, TOP + HEIGHT + PADDING, BACKGROUND);
		int textY = TOP + (HEIGHT - canvas.lineHeight()) / 2 + 1;

		canvas.fill(x, TOP, x + wTime, TOP + HEIGHT, CELL);
		canvas.centeredText(time, x + wTime / 2, textY, warning ? 0xFFFF5050 : TEXT);
		x += wTime + SPACING;

		if (wZones > 0) {
			int ix = x + CELL_PADDING;
			int iy = TOP + (HEIGHT - ICON) / 2;
			for (FfaStatePayload.Zone z : zones) {
				canvas.fill(ix, iy, ix + ICON, iy + ICON, 0xE0000000 | FfaZoneClient.rgb(z.state()));
				canvas.outline(ix, iy, ix + ICON, iy + ICON, 0xFFFFFFFF);
				if (z.state() == FfaStatePayload.ALONE && z.progress() > 0f) {
					int pw = Math.round((ICON - 2) * Math.min(1f, z.progress()));
					canvas.fill(ix + 1, iy + ICON - 3, ix + 1 + pw, iy + ICON - 1, 0xFFFFFFFF);
				}
				canvas.centeredText(z.label(), ix + ICON / 2 + 1, iy + (ICON - canvas.lineHeight()) / 2 + 1,
						0xFF000000);
				ix += ICON + 2;
			}
			x += wZones + SPACING;
		}

		canvas.fill(x, TOP, x + wLeader, TOP + HEIGHT, CELL);
		canvas.text("♛ " + leaderText, x + CELL_PADDING, textY, leaders.isEmpty() ? DIM : GOLD);
		x += wLeader + SPACING;

		if (meText != null) {
			canvas.fill(x, TOP, x + wMe, TOP + HEIGHT, CELL);
			canvas.text(meText, x + CELL_PADDING, textY, me.leader() ? GOLD : TEXT);
		}
	}
}

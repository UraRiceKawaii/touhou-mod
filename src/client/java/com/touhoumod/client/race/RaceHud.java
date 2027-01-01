package com.touhoumod.client.race;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.drive.DriveClient;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import com.touhoumod.network.RaceStatePayload;
import com.touhoumod.race.RaceConfig;
import com.touhoumod.race.RaceRecords;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * 레이싱 화면 표시. 왼쪽 위: 내 순위, 바퀴, 랩 시간, 전체 시간, 미니맵({@link RaceMinimap}). 오른쪽 위: 모든 참가자의 순위표.
 * 오른쪽 아래: 지금 속도 (시속, 1블록 = 1m). 가운데 위: 카운트다운, 끝날 때까지 남은 시간, 랩 시간, 마지막 바퀴, 거꾸로 달리기 경고. 시야 중앙은 비워 둔다.
 */
public final class RaceHud {
	private static final int PANEL = 0x90000000;
	private static final int TEXT = 0xFFFFFFFF;
	private static final int DIM = 0xFFAAAAAA;
	private static final int GOLD = 0xFFFFD84A;
	private static final int PINK = 0xFFFF9AD0;
	private static final int RED = 0xFFFF4040;
	private static final int ROW_SELF = 0x50FF7CC0;
	private static final int MARGIN = 6;
	private static final int PANEL_WIDTH = 104;
	private static final int ROW = 10;
	private static final int SPEED_WIDTH = 56;
	/** 화면 아래에서 속도 칸 위까지 (경험치, 게이지 표시 위). */
	private static final int SPEED_BOTTOM = 90;

	private RaceHud() {
	}

	public static void register() {
		HudRender.register(TouhouMod.id("race_hud"), RaceHud::draw);
	}

	private static void draw(HudCanvas canvas) {
		Minecraft mc = Minecraft.getInstance();
		if (!RaceClient.active() || mc.player == null) {
			return;
		}
		List<RaceStatePayload.Row> rows = RaceClient.state().rows();
		int mine = -1;
		for (int i = 0; i < rows.size(); i++) {
			if (rows.get(i).id().equals(mc.player.getUUID())) {
				mine = i;
			}
		}
		if (mine >= 0) {
			drawMine(canvas, rows.get(mine), mine + 1, rows.size());
		}
		RaceMinimap.draw(canvas, MARGIN, MARGIN + 62 + 4, PANEL_WIDTH);
		drawRanking(canvas, rows, mine);
		if (DriveClient.driving()) {
			drawSpeed(canvas);
		}
		drawTop(canvas);
	}

	private static void drawMine(HudCanvas canvas, RaceStatePayload.Row me, int rank, int count) {
		int x = MARGIN;
		int y = MARGIN;
		int elapsed = RaceClient.elapsed(canvas.partialTick());
		canvas.fill(x, y, x + PANEL_WIDTH, y + 62, PANEL);
		canvas.scaledCenteredText(tr("hud.touhoumod.race.rank", rank, count), x + PANEL_WIDTH / 2, y + 5, 2f,
				rank == 1 ? GOLD : TEXT);
		line(canvas, x, y + 27, tr("hud.touhoumod.race.lap"), me.lap() + "/" + RaceConfig.LAPS,
				me.lap() == RaceConfig.LAPS ? GOLD : TEXT);
		line(canvas, x, y + 38, tr("hud.touhoumod.race.lap_time"), me.time() >= 0 ? "-"
				: RaceRecords.format(Math.max(0, elapsed - RaceClient.state().lapStart())), TEXT);
		line(canvas, x, y + 49, tr("hud.touhoumod.race.total_time"),
				RaceRecords.format(me.time() >= 0 ? me.time() : elapsed), me.time() >= 0 ? GOLD : TEXT);
	}

	private static void line(HudCanvas canvas, int x, int y, String label, String value, int color) {
		canvas.text(label, x + 6, y, DIM);
		canvas.text(value, x + PANEL_WIDTH - 6 - canvas.textWidth(value), y, color);
	}

	/** 순위표: 모든 참가자. 한 줄에 다 안 들어가면 왼쪽으로 칸을 늘린다. */
	private static void drawRanking(HudCanvas canvas, List<RaceStatePayload.Row> rows, int mine) {
		int perColumn = Math.max(5, (canvas.height() * 3 / 5 - MARGIN) / ROW);
		for (int i = 0; i < rows.size(); i++) {
			RaceStatePayload.Row row = rows.get(i);
			int x1 = canvas.width() - MARGIN - i / perColumn * (PANEL_WIDTH + 4);
			int x0 = x1 - PANEL_WIDTH;
			int y = MARGIN + i % perColumn * ROW;
			canvas.fill(x0, y, x1, y + ROW, PANEL);
			if (i == mine) {
				canvas.fill(x0, y, x1, y + ROW, ROW_SELF);
			}
			String state = row.gone() ? tr("hud.touhoumod.race.out") : row.time() >= 0 ? tr("hud.touhoumod.race.goal")
					: row.lap() + "/" + RaceConfig.LAPS;
			int color = row.gone() ? 0xFF777777 : i == 0 ? GOLD : TEXT;
			String name = (i + 1) + " " + row.name();
			int room = PANEL_WIDTH - 10 - canvas.textWidth(state);
			while (name.length() > 1 && canvas.textWidth(name) > room) {
				name = name.substring(0, name.length() - 1);
			}
			canvas.text(name, x0 + 3, y + 1, color);
			canvas.text(state, x1 - 3 - canvas.textWidth(state), y + 1, row.time() >= 0 ? GOLD : DIM);
		}
	}

	private static void drawSpeed(HudCanvas canvas) {
		int color = DriveClient.boosting() ? GOLD : TEXT;
		int cx = canvas.width() - MARGIN - SPEED_WIDTH / 2;
		int y = canvas.height() - SPEED_BOTTOM;
		canvas.fill(cx - SPEED_WIDTH / 2, y, cx + SPEED_WIDTH / 2, y + 40, PANEL);
		canvas.scaledCenteredText(String.valueOf(Math.round(DriveClient.speed() * 3.6)), cx, y + 4, 2.5f, color);
		canvas.centeredText("km/h", cx, y + 29, DIM);
	}

	private static void drawTop(HudCanvas canvas) {
		int cx = canvas.width() / 2;
		int y = MARGIN + 2;
		if (RaceClient.holding()) {
			int seconds = (int) Math.ceil(RaceClient.countdownTicks(canvas.partialTick()) / 20.0);
			boolean ready = seconds > RaceConfig.COUNTDOWN_SECONDS;
			canvas.scaledCenteredText(ready ? tr("hud.touhoumod.race.ready") : String.valueOf(Math.max(1, seconds)), cx, y,
					ready ? 2f : 5f, ready ? TEXT : GOLD);
			return;
		}
		if (RaceClient.showGo()) {
			canvas.scaledCenteredText("GO!", cx, y, 5f, 0xFF7CFF8A);
			if (RaceClient.showLaunch()) {
				canvas.scaledCenteredText(tr("hud.touhoumod.race.launch"), cx, y + canvas.lineHeight() * 5 + 3, 1.5f, GOLD);
			}
			return;
		}
		double ending = RaceClient.endingTicks(canvas.partialTick());
		if (ending > 0.0) {
			int seconds = (int) Math.ceil(ending / 20.0);
			boolean warning = seconds <= RaceConfig.ENDING_WARNING_SECONDS;
			// 마지막 10초는 1초마다 커졌다가 돌아온다
			double beat = 1.0 - (seconds - ending / 20.0);
			float scale = warning ? 4f + 1f * (float) (beat * beat) : 3f;
			canvas.scaledCenteredText(String.valueOf(seconds), cx, y, scale, warning ? RED : TEXT);
			y += Math.round(canvas.lineHeight() * (warning ? 5f : 3f)) + 3;
		}
		if (RaceClient.state().wrongWay()) {
			boolean bright = System.currentTimeMillis() / 250 % 2 == 0;
			canvas.scaledCenteredText(tr("hud.touhoumod.race.wrong_way"), cx, y, 2f, bright ? RED : 0xFFFFC0C0);
			y += canvas.lineHeight() * 2 + 3;
		}
		if (RaceClient.finalLap()) {
			canvas.scaledCenteredText(tr("hud.touhoumod.race.final_lap"), cx, y, 2f, PINK);
			y += canvas.lineHeight() * 2 + 3;
		}
		int lap = RaceClient.lapTime();
		if (lap >= 0) {
			canvas.scaledCenteredText(tr("hud.touhoumod.race.lap_done", RaceRecords.format(lap)), cx, y, 1.5f,
					RaceClient.lapBest() ? GOLD : TEXT);
			if (RaceClient.lapBest()) {
				canvas.centeredText(tr("hud.touhoumod.race.best"), cx, y + canvas.lineHeight() * 3 / 2 + 2, GOLD);
			}
		}
	}

	static String tr(String key, Object... args) {
		return Component.translatable(key, args).getString();
	}
}

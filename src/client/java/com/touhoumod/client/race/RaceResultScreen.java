package com.touhoumod.client.race;

import com.touhoumod.client.render.CanvasScreen;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.network.RaceResultPayload;
import com.touhoumod.race.RaceConfig;
import com.touhoumod.race.RaceRecords;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 레이싱 결과 화면: 순위, 이름, 전체 시간, 가장 빠른 랩, 1등과의 차이. {@link RaceConfig#RESULT_SCREEN_SECONDS}초 뒤나 ESC로 닫힌다.
 */
public final class RaceResultScreen implements CanvasScreen.Content {
	private static final int TEXT = 0xFFFFFFFF;
	private static final int DIM = 0xFFAAAAAA;
	private static final int GOLD = 0xFFFFD84A;
	private static final int ROW = 13;
	private static final int GAP = 18;

	private final RaceResultPayload result;
	private int ticksLeft = RaceConfig.RESULT_SCREEN_SECONDS * 20;

	private RaceResultScreen(RaceResultPayload result) {
		this.result = result;
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(RaceResultPayload.TYPE, (payload, context) ->
				CanvasScreen.open(Component.translatable("result.touhoumod.race.title"), new RaceResultScreen(payload)));
	}

	@Override
	public boolean tick() {
		return --ticksLeft > 0;
	}

	@Override
	public void draw(HudCanvas canvas, int mouseX, int mouseY) {
		int cx = canvas.width() / 2;
		canvas.fill(0, 0, canvas.width(), canvas.height(), 0xA0000000);
		canvas.scaledCenteredText(RaceHud.tr("result.touhoumod.race.title"), cx, 14, 2f, GOLD);

		List<RaceResultPayload.Row> rows = result.rows();
		List<String[]> lines = new ArrayList<>();
		lines.add(new String[]{RaceHud.tr("result.touhoumod.race.rank"), RaceHud.tr("result.touhoumod.race.name"),
				RaceHud.tr("result.touhoumod.race.time"), RaceHud.tr("result.touhoumod.race.best_lap"),
				RaceHud.tr("result.touhoumod.race.gap")});
		int first = rows.isEmpty() ? -1 : rows.getFirst().time();
		for (int i = 0; i < rows.size(); i++) {
			RaceResultPayload.Row row = rows.get(i);
			boolean done = row.time() >= 0;
			lines.add(new String[]{done ? String.valueOf(i + 1) : "-", row.name(),
					done ? RaceRecords.format(row.time()) + (row.bestTime() ? " ★" : "") : RaceHud.tr("result.touhoumod.race.dnf"),
					RaceRecords.format(row.bestLap()),
					done && i > 0 ? String.format(Locale.ROOT, "+%.2f", (row.time() - first) / 1000.0) : "-"});
		}
		int[] widths = new int[5];
		int total = GAP * 4;
		for (int c = 0; c < widths.length; c++) {
			for (String[] line : lines) {
				widths[c] = Math.max(widths[c], canvas.textWidth(line[c]));
			}
			total += widths[c];
		}
		int x0 = cx - total / 2;
		int y = 42;
		int shown = Math.min(lines.size(), Math.max(2, (canvas.height() - y - 24) / ROW));
		canvas.fill(x0 - 8, y - 5, x0 + total + 8, y + shown * ROW, 0xB0101018);
		Minecraft mc = Minecraft.getInstance();
		for (int i = 0; i < shown; i++) {
			RaceResultPayload.Row row = i == 0 ? null : rows.get(i - 1);
			if (row != null && mc.player != null && row.id().equals(mc.player.getUUID())) {
				canvas.fill(x0 - 8, y - 2, x0 + total + 8, y + ROW - 3, 0x50FF7CC0);
			}
			int color = row == null || row.time() < 0 ? DIM : i == 1 ? GOLD : TEXT;
			int x = x0;
			for (int c = 0; c < widths.length; c++) {
				canvas.text(lines.get(i)[c], x, y, color);
				x += widths[c] + GAP;
			}
			y += ROW;
		}
		canvas.centeredText(Component.translatable("result.touhoumod.race.footer", Math.max(1, (ticksLeft + 19) / 20))
				.getString(), cx, canvas.height() - 14, 0xFFBBBBBB);
	}
}

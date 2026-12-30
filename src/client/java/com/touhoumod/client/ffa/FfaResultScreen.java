package com.touhoumod.client.ffa;

import com.touhoumod.client.level.PlayerListHud;
import com.touhoumod.client.render.CanvasScreen;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.network.FfaResultPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 개인전 결과 화면: 위에 우승 문구, 가운데 1~3등 단상 (1등 가운데 가장 크게, 2등 왼쪽, 3등 오른쪽),
 * 아래에 4등부터 순위표 (순위, 이름, 캐릭터, 레벨, 점수, 킬/데스, 준 데미지).
 */
final class FfaResultScreen implements CanvasScreen.Content {
	private static final int DIM_BACKGROUND = 0xA0000000;
	private static final int TABLE_BACKGROUND = 0xB0101018;
	private static final int HEADER_TEXT = 0xFFAAAAAA;
	private static final int TEXT = 0xFFFFFFFF;
	private static final int DIM_TEXT = 0xFF888888;
	private static final int SCORE_TEXT = 0xFFFFC94A;
	private static final int ROW_SELF = 0x30FFFFFF;
	private static final int FOOTER_TEXT = 0xFFBBBBBB;
	/** 1, 2, 3등 색 (금, 은, 동). */
	private static final int[] MEDAL = {0xFFD84A, 0xD6DCE4, 0xD88A4A};
	private static final int ROW_HEIGHT = 11;
	private static final int COLUMN_GAP = 12;

	private boolean held;
	private int ticksLeft;

	FfaResultScreen(boolean held, int ticks) {
		this.held = held;
		this.ticksLeft = ticks;
	}

	@Override
	public boolean tick() {
		if (!FfaResultClientState.available()) {
			return false;
		}
		return held || --ticksLeft > 0;
	}

	@Override
	public boolean playerListKey(boolean down) {
		if (down) {
			held = true;
			return false;
		}
		return held;
	}

	@Override
	public void closed() {
		FfaResultClientState.onClosed(this);
	}

	@Override
	public void draw(HudCanvas canvas, int mouseX, int mouseY) {
		FfaResultPayload result = FfaResultClientState.result();
		int width = canvas.width();
		int cx = width / 2;
		canvas.fill(0, 0, width, canvas.height(), DIM_BACKGROUND);
		if (result == null) {
			return;
		}
		List<FfaResultPayload.Row> rows = result.rows();
		int y = 12;

		// 우승 문구
		List<String> winners = new ArrayList<>();
		for (FfaResultPayload.Row r : rows) {
			if (r.rank() == 1) {
				winners.add(r.name());
			}
		}
		String title = winners.isEmpty() ? tr("result.touhoumod.draw")
				: winners.size() == 1 ? Component.translatable("result.touhoumod.ffa.win", winners.get(0)).getString()
				: Component.translatable("result.touhoumod.ffa.win_shared", String.join(", ", winners)).getString();
		canvas.scaledCenteredText(title, cx, y, 2.0f, 0xFF000000 | MEDAL[0]);
		y += canvas.lineHeight() * 2 + 10;

		// 단상: 2등 왼쪽, 1등 가운데, 3등 오른쪽
		int podiumWidth = Math.min(140, (width - 40) / 3);
		int baseY = y + 92;
		int[] order = {1, 0, 2};
		int[] offsets = {-podiumWidth - 8, 0, podiumWidth + 8};
		int[] heights = {50, 70, 36};
		for (int slot = 0; slot < 3; slot++) {
			int index = order[slot];
			if (index >= rows.size()) {
				continue;
			}
			drawPodium(canvas, rows.get(index), cx + offsets[slot], baseY, podiumWidth, heights[slot],
					index == 0 ? 1.6f : 1.2f);
		}
		y = baseY + 10;

		// 4등부터
		if (rows.size() > 3) {
			String[] header = {tr("tablist.touhoumod.col.rank"), tr("tablist.touhoumod.col.name"),
					tr("tablist.touhoumod.col.character"), tr("tablist.touhoumod.col.level"),
					tr("tablist.touhoumod.col.score"), tr("tablist.touhoumod.col.kd"), tr("result.touhoumod.ffa.damage")};
			List<String[]> lines = new ArrayList<>();
			for (int i = 3; i < rows.size(); i++) {
				FfaResultPayload.Row r = rows.get(i);
				lines.add(new String[]{String.valueOf(r.rank()), r.name(), PlayerListHud.characterName(r.character()),
						"Lv." + r.level(), String.valueOf(r.score()), r.kills() + " / " + r.deaths(),
						String.valueOf(r.damage())});
			}
			int[] widths = new int[header.length];
			for (int i = 0; i < header.length; i++) {
				widths[i] = canvas.textWidth(header[i]);
				for (String[] line : lines) {
					widths[i] = Math.max(widths[i], canvas.textWidth(line[i]));
				}
			}
			int tableWidth = COLUMN_GAP * (widths.length - 1);
			for (int w : widths) {
				tableWidth += w;
			}
			int x = cx - tableWidth / 2;
			canvas.fill(x - 5, y - 4, x + tableWidth + 5, y + ROW_HEIGHT * (lines.size() + 1) + 2, TABLE_BACKGROUND);
			drawColumns(canvas, x, y, widths, header, HEADER_TEXT);
			y += ROW_HEIGHT;
			Minecraft mc = Minecraft.getInstance();
			for (int i = 0; i < lines.size(); i++) {
				if (mc.player != null && rows.get(i + 3).id().equals(mc.player.getUUID())) {
					canvas.fill(x - 5, y - 1, x + tableWidth + 5, y + ROW_HEIGHT - 1, ROW_SELF);
				}
				drawColumns(canvas, x, y, widths, lines.get(i), TEXT);
				y += ROW_HEIGHT;
			}
		}

		canvas.centeredText(held ? tr("result.touhoumod.footer_held")
				: Component.translatable("result.touhoumod.footer_auto", Math.max(1, (ticksLeft + 19) / 20)).getString(), cx,
				canvas.height() - 14, FOOTER_TEXT);
	}

	/** 단상 하나: 위에 이름(크게)과 캐릭터, 단상 안에 순위와 점수, 아래 킬/데스. */
	private static void drawPodium(HudCanvas canvas, FfaResultPayload.Row row, int cx, int baseY, int width,
			int height, float nameScale) {
		int medal = MEDAL[Math.max(0, Math.min(2, row.rank() - 1))];
		int x0 = cx - width / 2;
		int top = baseY - height;
		canvas.fill(x0, top, x0 + width, baseY, 0xD0101018);
		canvas.fill(x0, top, x0 + width, baseY, 0x40000000 | (medal & 0xFFFFFF));
		canvas.outline(x0, top, x0 + width, baseY, 0xFF000000 | medal);
		// 단상 안: 순위 (크게), 점수
		canvas.scaledCenteredText(String.valueOf(row.rank()), cx, top + 4, 2.0f, 0xFF000000 | medal);
		String score = Component.translatable("result.touhoumod.ffa.score", row.score()).getString();
		canvas.centeredText(score, cx, top + 4 + canvas.lineHeight() * 2 + 2, SCORE_TEXT);
		if (height > 44) {
			canvas.centeredText(row.kills() + " / " + row.deaths(), cx, top + 4 + canvas.lineHeight() * 3 + 4, TEXT);
		}
		// 단상 위: 이름, 캐릭터
		int nameY = top - 4 - Math.round(canvas.lineHeight() * nameScale) - canvas.lineHeight() - 2;
		canvas.scaledCenteredText(row.name(), cx, nameY, nameScale, 0xFF000000 | medal);
		String character = PlayerListHud.characterName(row.character()) + " · Lv." + row.level();
		canvas.centeredText(character, cx, top - 2 - canvas.lineHeight(), character.startsWith("-") ? DIM_TEXT : TEXT);
	}

	private static void drawColumns(HudCanvas canvas, int x, int y, int[] widths, String[] texts, int color) {
		for (int i = 0; i < widths.length; i++) {
			canvas.text(texts[i], x, y, color);
			x += widths[i] + COLUMN_GAP;
		}
	}

	private static String tr(String key) {
		return Component.translatable(key).getString();
	}
}

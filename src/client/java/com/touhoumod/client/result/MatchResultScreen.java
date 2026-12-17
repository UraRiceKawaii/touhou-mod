package com.touhoumod.client.result;

import com.touhoumod.client.level.PlayerListHud;
import com.touhoumod.client.render.CanvasScreen;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.contribution.ContributionSource;
import com.touhoumod.network.MatchResultPayload;
import com.touhoumod.team.ZoneTeam;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 게임 결과 화면. 위쪽에 승패와 MVP, 아래에 팀별 표(이름, 캐릭터, 최종 레벨, 기여도, 킬 / 데스 / 어시스트).
 * 줄은 팀 안에서 기여도가 높은 순서. 전체 1위는 "MVP", 각 팀 1위는 ★ 표시.
 * 줄(이름)에 마우스를 올리면 기여도를 어디서 얼마나 얻었는지 말풍선으로 보여 준다.
 *
 * <p>자동으로 뜬 화면은 정해진 시간이 지나면 닫히고, 탭으로 연 화면은 탭에서 손을 떼면 닫힌다. ESC로도 닫힌다.
 */
final class MatchResultScreen implements CanvasScreen.Content {
	private static final int ROW_HEIGHT = 11;
	private static final int HEADER_HEIGHT = 12;
	private static final int SECTION_GAP = 6;
	private static final int COLUMN_GAP = 12;
	private static final int PADDING = 5;

	private static final int DIM_BACKGROUND = 0xA0000000;
	private static final int TABLE_BACKGROUND = 0xB0101018;
	private static final int ROW_HOVER = 0x40FFFFFF;
	private static final int ROW_SELF = 0x20FFFFFF;
	private static final int HEADER_TEXT = 0xFFAAAAAA;
	private static final int TEXT = 0xFFFFFFFF;
	private static final int DIM_TEXT = 0xFF888888;
	private static final int LEVEL_TEXT = 0xFFFFE066;
	private static final int POINTS_TEXT = 0xFFFFC94A;
	private static final int GOLD = 0xFFD84A;
	private static final int FOOTER_TEXT = 0xFFBBBBBB;

	private MatchResultPayload result;
	/** 탭을 누르고 있는 동안만 보이는 화면인지. */
	private boolean held;
	/** 자동으로 뜬 화면이 남은 틱. */
	private int ticksLeft;

	MatchResultScreen(MatchResultPayload result, boolean held, int ticks) {
		this.result = result;
		this.held = held;
		this.ticksLeft = ticks;
	}

	void setResult(MatchResultPayload result) {
		this.result = result;
	}

	// ===================== 화면 규칙 =====================

	@Override
	public boolean tick() {
		if (!MatchResultClientState.available()) {
			return false; // 다음 게임이 시작됨
		}
		if (!held && --ticksLeft <= 0) {
			return false;
		}
		return true;
	}

	@Override
	public boolean playerListKey(boolean down) {
		if (down) {
			held = true; // 자동으로 뜬 화면에서 탭을 누르면, 떼는 순간 닫힌다
			return false;
		}
		return held;
	}

	@Override
	public void closed() {
		MatchResultClientState.onClosed(this);
	}

	// ===================== 그리기 =====================

	private record Section(ZoneTeam team, List<MatchResultPayload.Row> rows) {
	}

	@Override
	public void draw(HudCanvas canvas, int mouseX, int mouseY) {
		int width = canvas.width();
		int cx = width / 2;
		canvas.fill(0, 0, width, canvas.height(), DIM_BACKGROUND);

		ZoneTeam winner = ZoneTeam.fromByte(result.winner());
		int y = 12;

		// 승패
		String title;
		int titleRgb;
		if (result.forced()) {
			title = tr("result.touhoumod.stopped");
			titleRgb = 0xAAAAAA;
		} else if (winner == null) {
			title = tr("result.touhoumod.draw");
			titleRgb = 0xFFFFFF;
		} else {
			title = Component.translatable("result.touhoumod.win", winner.displayName()).getString();
			titleRgb = winner.rgb();
		}
		canvas.scaledCenteredText(title, cx, y, 2.0f, 0xFF000000 | titleRgb);
		y += canvas.lineHeight() * 2 + 4;

		// 점령지 수: 블루 2 : 1 레드
		String blue = ZoneTeam.BLUE.displayName().getString() + " " + result.blueZones();
		String colon = "  :  ";
		String red = result.redZones() + " " + ZoneTeam.RED.displayName().getString();
		String label = tr("result.touhoumod.zones") + "  ";
		int total = canvas.textWidth(label) + canvas.textWidth(blue) + canvas.textWidth(colon) + canvas.textWidth(red);
		int x = cx - total / 2;
		canvas.text(label, x, y, HEADER_TEXT);
		x += canvas.textWidth(label);
		canvas.text(blue, x, y, 0xFF000000 | ZoneTeam.BLUE.nameColor().rgb());
		x += canvas.textWidth(blue);
		canvas.text(colon, x, y, HEADER_TEXT);
		x += canvas.textWidth(colon);
		canvas.text(red, x, y, 0xFF000000 | ZoneTeam.RED.nameColor().rgb());
		y += canvas.lineHeight() + 8;

		// MVP
		MatchResultPayload.Row mvp = null;
		for (MatchResultPayload.Row row : result.rows()) {
			if (row.badge() == MatchResultPayload.BADGE_MVP) {
				mvp = row;
			}
		}
		if (mvp != null) {
			float time = Minecraft.getInstance().level == null ? 0f
					: Minecraft.getInstance().level.getGameTime() + canvas.partialTick();
			float glow = 0.8f + 0.2f * (float) Math.sin(time / 5f);
			canvas.scaledCenteredText("★ MVP ★", cx, y, 1.6f, argb(GOLD, glow));
			y += (int) (canvas.lineHeight() * 1.6f) + 3;
			ZoneTeam team = ZoneTeam.fromByte(mvp.team());
			String line = mvp.name() + "  ·  " + PlayerListHud.characterName(mvp.character()) + "  ·  "
					+ Component.translatable("result.touhoumod.points", mvp.total()).getString();
			canvas.centeredText(line, cx, y, 0xFF000000 | (team == null ? 0xFFFFFF : team.nameColor().rgb()));
			y += canvas.lineHeight() + 10;
		} else {
			y += 4;
		}

		y = drawTable(canvas, y, mouseX, mouseY, winner);

		// 안내
		y += 8;
		canvas.centeredText(tr("result.touhoumod.hint"), cx, y, FOOTER_TEXT);
		y += canvas.lineHeight() + 2;
		String footer = held ? tr("result.touhoumod.footer_held")
				: Component.translatable("result.touhoumod.footer_auto", (ticksLeft + 19) / 20).getString();
		canvas.centeredText(footer, cx, y, DIM_TEXT);
	}

	/** 팀별 표를 그리고, 표 아래 y를 돌려준다. 마우스가 올라간 줄은 내역 말풍선을 띄운다. */
	private int drawTable(HudCanvas canvas, int top, int mouseX, int mouseY, ZoneTeam winner) {
		List<Section> sections = new ArrayList<>();
		for (ZoneTeam team : ZoneTeam.values()) {
			List<MatchResultPayload.Row> rows = new ArrayList<>();
			for (MatchResultPayload.Row row : result.rows()) {
				if (ZoneTeam.fromByte(row.team()) == team) {
					rows.add(row); // 서버가 기여도 순서로 보낸다
				}
			}
			sections.add(new Section(team, rows));
		}

		String[] headers = {"", tr("tablist.touhoumod.col.name"), tr("tablist.touhoumod.col.character"),
				tr("tablist.touhoumod.col.level"), tr("tablist.touhoumod.col.contribution"),
				tr("result.touhoumod.col.kda")};
		int[] widths = new int[headers.length];
		for (int i = 0; i < headers.length; i++) {
			widths[i] = canvas.textWidth(headers[i]);
		}
		widths[0] = Math.max(canvas.textWidth("MVP") + 4, canvas.textWidth("★"));
		for (Section section : sections) {
			for (MatchResultPayload.Row row : section.rows()) {
				String[] cells = cells(row);
				for (int i = 1; i < cells.length; i++) {
					widths[i] = Math.max(widths[i], canvas.textWidth(cells[i]));
				}
			}
		}
		int width = COLUMN_GAP * (widths.length - 1);
		for (int w : widths) {
			width += w;
		}
		for (Section section : sections) {
			width = Math.max(width, canvas.textWidth(sectionTitle(section, winner)));
		}

		int height = ROW_HEIGHT;
		for (Section section : sections) {
			height += SECTION_GAP + HEADER_HEIGHT + Math.max(1, section.rows().size()) * ROW_HEIGHT;
		}
		int x = (canvas.width() - width) / 2;
		int y = top;
		canvas.fill(x - PADDING, y - PADDING, x + width + PADDING, y + height + PADDING, TABLE_BACKGROUND);

		// 열 이름
		int cx = x;
		for (int i = 0; i < headers.length; i++) {
			canvas.text(headers[i], cx, y, HEADER_TEXT);
			cx += widths[i] + COLUMN_GAP;
		}
		y += ROW_HEIGHT;

		Minecraft mc = Minecraft.getInstance();
		MatchResultPayload.Row hovered = null;
		for (Section section : sections) {
			y += SECTION_GAP;
			int rgb = section.team().nameColor().rgb();
			canvas.fill(x - PADDING, y, x + width + PADDING, y + HEADER_HEIGHT - 1, argb(rgb, 0.35f));
			canvas.fill(x - PADDING, y, x - PADDING + 2, y + HEADER_HEIGHT - 1, 0xFF000000 | rgb);
			canvas.text(sectionTitle(section, winner), x, y + 2, 0xFF000000 | rgb);
			y += HEADER_HEIGHT;
			if (section.rows().isEmpty()) {
				canvas.text(tr("result.touhoumod.no_players"), x, y, DIM_TEXT);
				y += ROW_HEIGHT;
				continue;
			}
			for (MatchResultPayload.Row row : section.rows()) {
				boolean over = mouseX >= x - PADDING && mouseX < x + width + PADDING
						&& mouseY >= y - 1 && mouseY < y + ROW_HEIGHT - 1;
				boolean self = mc.player != null && row.id().equals(mc.player.getUUID());
				if (over) {
					canvas.fill(x - PADDING, y - 1, x + width + PADDING, y + ROW_HEIGHT - 1, ROW_HOVER);
					hovered = row;
				} else if (self) {
					canvas.fill(x - PADDING, y - 1, x + width + PADDING, y + ROW_HEIGHT - 1, ROW_SELF);
				}
				drawRow(canvas, x, y, widths, row, rgb);
				y += ROW_HEIGHT;
			}
		}

		if (hovered != null) {
			canvas.tooltip(breakdown(hovered), mouseX, mouseY);
		}
		return y + PADDING;
	}

	private void drawRow(HudCanvas canvas, int x, int y, int[] widths, MatchResultPayload.Row row, int teamRgb) {
		String[] cells = cells(row);
		// 배지
		if (row.badge() == MatchResultPayload.BADGE_MVP) {
			canvas.fill(x, y - 1, x + widths[0], y + ROW_HEIGHT - 2, 0xFF000000 | GOLD);
			canvas.centeredText("MVP", x + widths[0] / 2, y, 0xFF402800);
		} else if (row.badge() == MatchResultPayload.BADGE_TEAM_BEST) {
			canvas.centeredText("★", x + widths[0] / 2, y, 0xFF000000 | GOLD);
		}
		int cx = x + widths[0] + COLUMN_GAP;
		int[] colors = {0, row.online() ? 0xFF000000 | teamRgb : DIM_TEXT,
				cells[2].equals("-") ? DIM_TEXT : TEXT, LEVEL_TEXT, POINTS_TEXT, TEXT};
		for (int i = 1; i < cells.length; i++) {
			canvas.text(cells[i], cx, y, colors[i]);
			cx += widths[i] + COLUMN_GAP;
		}
	}

	private static String[] cells(MatchResultPayload.Row row) {
		String name = row.online() ? row.name() : row.name() + " " + tr("result.touhoumod.left");
		return new String[]{"", name, PlayerListHud.characterName(row.character()), "Lv." + row.level(),
				String.valueOf(row.total()), row.kills() + " / " + row.deaths() + " / " + row.assists()};
	}

	private String sectionTitle(Section section, ZoneTeam winner) {
		String outcome;
		if (result.forced() || winner == null) {
			outcome = "";
		} else {
			outcome = "  " + tr(section.team() == winner ? "result.touhoumod.victory" : "result.touhoumod.defeat");
		}
		return section.team().displayName().getString() + " (" + section.rows().size() + ")" + outcome;
	}

	/** 마우스 말풍선: 이름, 기여도 합계, 항목별 점수, 킬 / 데스 / 어시스트. */
	private static List<HudCanvas.TextLine> breakdown(MatchResultPayload.Row row) {
		ZoneTeam team = ZoneTeam.fromByte(row.team());
		List<HudCanvas.TextLine> lines = new ArrayList<>();
		lines.add(new HudCanvas.TextLine(row.name(), team == null ? 0xFFFFFF : team.nameColor().rgb()));
		lines.add(new HudCanvas.TextLine(
				Component.translatable("result.touhoumod.tooltip.total", row.total()).getString(), GOLD));
		for (ContributionSource source : ContributionSource.values()) {
			int value = row.points(source.ordinal());
			if (value == 0 && !source.shownWhenZero()) {
				continue;
			}
			String text = "  " + tr(source.translationKey()) + "  " + value;
			if (source == ContributionSource.KILL) {
				text += "  " + Component.translatable("result.touhoumod.tooltip.count", row.kills()).getString();
			} else if (source == ContributionSource.ASSIST) {
				text += "  " + Component.translatable("result.touhoumod.tooltip.count", row.assists()).getString();
			}
			lines.add(new HudCanvas.TextLine(text, value > 0 ? 0xFFFFFF : 0x777777));
		}
		lines.add(new HudCanvas.TextLine(Component.translatable("result.touhoumod.tooltip.kda",
				row.kills(), row.deaths(), row.assists()).getString(), 0x8FD8FF));
		return lines;
	}

	private static String tr(String key) {
		return Component.translatable(key).getString();
	}

	private static int argb(int rgb, float alpha) {
		int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
		return (a << 24) | (rgb & 0xFFFFFF);
	}
}

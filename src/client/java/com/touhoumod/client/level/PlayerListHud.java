package com.touhoumod.client.level;

import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.Characters;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import com.touhoumod.network.PlayerStatusPayload;
import com.touhoumod.team.ZoneTeam;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 탭 플레이어 목록 (바닐라 목록을 대신한다). 탭을 누르고 있는 동안 화면 위쪽 가운데에 보인다.
 * 블루 팀, 레드 팀, 팀 없음 순서로 나눠서, 플레이어마다 이름(팀 색), 캐릭터, 레벨, 궁극기 상태를 보여 준다.
 * 궁극기는 가득 차면 금색으로 깜빡이는 "준비!", 아니면 게이지 %. 우리 팀, 상대 팀 모두 보인다.
 * 레벨, 캐릭터, 궁극기 정보는 서버가 보낸 {@link PlayerStatusPayload}에서 읽는다.
 */
public final class PlayerListHud {
	/** 현황판({@code MatchHud}) 아래. */
	private static final int TOP = 34;
	private static final int PADDING = 4;
	private static final int ROW_HEIGHT = 10;
	private static final int HEADER_HEIGHT = 12;
	private static final int SECTION_GAP = 4;
	private static final int COLUMN_GAP = 12;

	private static final int BACKGROUND = 0xA0000000;
	private static final int ROW_SELF = 0x30FFFFFF;
	private static final int HEADER_TEXT = 0xFFAAAAAA;
	private static final int NO_TEAM_RGB = 0xAAAAAA;
	private static final int TEXT = 0xFFFFFFFF;
	private static final int DIM_TEXT = 0xFF888888;
	private static final int LEVEL_TEXT = 0xFFFFE066;
	private static final int ULT_TEXT = 0xFF8FD8FF;
	private static final int ULT_READY_RGB = 0xFFC21A;

	private record Row(PlayerInfo info, String name, int nameRgb, String character, String level,
			String ult, boolean ultReady, boolean self) {
	}

	private PlayerListHud() {
	}

	public static void register() {
		HudRender.replacePlayerList(PlayerListHud::draw);
	}

	private static void draw(HudCanvas canvas) {
		Minecraft mc = Minecraft.getInstance();
		ClientPacketListener connection = mc.getConnection();
		if (mc.player == null || mc.level == null || connection == null || !mc.options.keyPlayerList.isDown()) {
			return;
		}

		// 팀별로 나누기
		Map<ZoneTeam, List<Row>> teams = new EnumMap<>(ZoneTeam.class);
		List<Row> noTeam = new ArrayList<>();
		for (PlayerInfo info : connection.getListedOnlinePlayers()) {
			PlayerTeam scoreboardTeam = info.getTeam();
			ZoneTeam team = scoreboardTeam == null ? null : ZoneTeam.byScoreboardName(scoreboardTeam.getName());
			Row row = row(info, team, mc);
			if (team == null) {
				noTeam.add(row);
			} else {
				teams.computeIfAbsent(team, t -> new ArrayList<>()).add(row);
			}
		}
		Comparator<Row> byName = Comparator.comparing(Row::name, String.CASE_INSENSITIVE_ORDER);
		teams.values().forEach(list -> list.sort(byName));
		noTeam.sort(byName);

		// 열 너비
		String colName = Component.translatable("tablist.touhoumod.col.name").getString();
		String colCharacter = Component.translatable("tablist.touhoumod.col.character").getString();
		String colLevel = Component.translatable("tablist.touhoumod.col.level").getString();
		String colUlt = Component.translatable("tablist.touhoumod.col.ultimate").getString();
		int wName = canvas.textWidth(colName);
		int wCharacter = canvas.textWidth(colCharacter);
		int wLevel = canvas.textWidth(colLevel);
		int wUlt = canvas.textWidth(colUlt);
		List<Row> all = new ArrayList<>(noTeam);
		teams.values().forEach(all::addAll);
		for (Row row : all) {
			wName = Math.max(wName, canvas.textWidth(row.name()));
			wCharacter = Math.max(wCharacter, canvas.textWidth(row.character()));
			wLevel = Math.max(wLevel, canvas.textWidth(row.level()));
			wUlt = Math.max(wUlt, canvas.textWidth(row.ult()));
		}
		int[] columns = {wName, wCharacter, wLevel, wUlt};
		int width = wName + wCharacter + wLevel + wUlt + COLUMN_GAP * 3;

		// 섹션 목록 (빈 팀도 머리줄은 보여 준다)
		List<Section> sections = new ArrayList<>();
		for (ZoneTeam team : ZoneTeam.values()) {
			List<Row> rows = teams.getOrDefault(team, List.of());
			sections.add(new Section(team.displayName().getString() + " (" + rows.size() + ")",
					team.nameColor().rgb(), rows));
		}
		if (!noTeam.isEmpty()) {
			sections.add(new Section(Component.translatable("tablist.touhoumod.no_team").getString()
					+ " (" + noTeam.size() + ")", NO_TEAM_RGB, noTeam));
		}
		for (Section section : sections) {
			width = Math.max(width, canvas.textWidth(section.title()));
		}

		int height = ROW_HEIGHT; // 열 이름 줄
		for (Section section : sections) {
			height += SECTION_GAP + HEADER_HEIGHT + section.rows().size() * ROW_HEIGHT;
		}

		int x = (canvas.width() - width) / 2;
		int y = TOP;
		canvas.fill(x - PADDING, y - PADDING, x + width + PADDING, y + height + PADDING, BACKGROUND);

		// 열 이름
		drawColumns(canvas, x, y, columns, new String[]{colName, colCharacter, colLevel, colUlt},
				new int[]{HEADER_TEXT, HEADER_TEXT, HEADER_TEXT, HEADER_TEXT});
		y += ROW_HEIGHT;

		float time = mc.level.getGameTime() + canvas.partialTick();
		float blink = 0.65f + 0.35f * (float) Math.sin(time / 4f);
		for (Section section : sections) {
			y += SECTION_GAP;
			// 머리줄: 팀 색 띠 + 팀 이름
			canvas.fill(x - PADDING, y, x + width + PADDING, y + HEADER_HEIGHT - 1, argb(section.rgb(), 0.35f));
			canvas.fill(x - PADDING, y, x - PADDING + 2, y + HEADER_HEIGHT - 1, 0xFF000000 | section.rgb());
			canvas.text(section.title(), x, y + 2, 0xFF000000 | section.rgb());
			y += HEADER_HEIGHT;
			for (Row row : section.rows()) {
				if (row.self()) {
					canvas.fill(x - PADDING, y - 1, x + width + PADDING, y + ROW_HEIGHT - 1, ROW_SELF);
				}
				int ultColor = row.ultReady() ? argb(ULT_READY_RGB, blink)
						: row.ult().equals("-") ? DIM_TEXT : ULT_TEXT;
				drawColumns(canvas, x, y, columns,
						new String[]{row.name(), row.character(), row.level(), row.ult()},
						new int[]{0xFF000000 | row.nameRgb(), row.character().equals("-") ? DIM_TEXT : TEXT,
								LEVEL_TEXT, ultColor});
				y += ROW_HEIGHT;
			}
		}
	}

	private record Section(String title, int rgb, List<Row> rows) {
	}

	private static void drawColumns(HudCanvas canvas, int x, int y, int[] widths, String[] texts, int[] colors) {
		for (int i = 0; i < widths.length; i++) {
			canvas.text(texts[i], x, y, colors[i]);
			x += widths[i] + COLUMN_GAP;
		}
	}

	private static Row row(PlayerInfo info, ZoneTeam team, Minecraft mc) {
		String name = info.getProfile().name();
		int nameRgb = team == null ? 0xFFFFFF : team.nameColor().rgb();
		PlayerStatusPayload.Entry status = LevelClientState.status(info.getProfile().id());
		String character = "-";
		String level = "-";
		String ult = "-";
		boolean ready = false;
		if (status != null) {
			level = "Lv." + status.level();
			Identifier id = status.character().isEmpty() ? null : Identifier.tryParse(status.character());
			CharacterDefinition definition = id == null ? null : Characters.get(id);
			if (definition != null && definition.selectItem() != null) {
				character = Component.translatable(definition.selectItem().getDescriptionId()).getString();
			}
			if (status.ultPercent() >= 0) {
				ready = status.ultReady();
				ult = ready ? "★ " + Component.translatable("tablist.touhoumod.ult_ready").getString()
						: status.ultPercent() + "%";
			}
		}
		boolean self = mc.player != null && info.getProfile().id().equals(mc.player.getUUID());
		return new Row(info, name, nameRgb, character, level, ult, ready, self);
	}

	private static int argb(int rgb, float alpha) {
		int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
		return (a << 24) | (rgb & 0xFFFFFF);
	}
}

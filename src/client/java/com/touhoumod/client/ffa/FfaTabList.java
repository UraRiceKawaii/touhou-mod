package com.touhoumod.client.ffa;

import com.touhoumod.client.level.LevelClientState;
import com.touhoumod.client.level.PlayerListHud;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.network.FfaStatePayload;
import com.touhoumod.network.PlayerStatusPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 개인전 탭 목록 (게임 중): 점수 순서로 순위, 이름, 캐릭터, 레벨, 점수, 킬/데스, 궁극기 준비. 1위는 금색 왕관.
 * 참가하지 않은 접속자는 아래 "관전" 칸에 이름만.
 */
public final class FfaTabList {
	private static final int TOP = 34;
	private static final int PADDING = 4;
	private static final int ROW_HEIGHT = 10;
	private static final int HEADER_HEIGHT = 12;
	private static final int SECTION_GAP = 4;
	private static final int COLUMN_GAP = 12;
	private static final int BACKGROUND = 0xA0000000;
	private static final int ROW_SELF = 0x30FFFFFF;
	private static final int HEADER_TEXT = 0xFFAAAAAA;
	private static final int TEXT = 0xFFFFFFFF;
	private static final int DIM_TEXT = 0xFF888888;
	private static final int LEVEL_TEXT = 0xFFFFE066;
	private static final int SCORE_TEXT = 0xFFFFC94A;
	private static final int ULT_TEXT = 0xFF8FD8FF;
	private static final int GOLD = 0xFFFFD84A;
	private static final int ULT_READY_RGB = 0xFFC21A;
	private static final int SECTION_RGB = 0xFFB347;
	private static final int SPECTATOR_RGB = 0x777777;

	private FfaTabList() {
	}

	/** 개인전 게임 중이면 그리고 true (팀전 목록은 그리지 않음). */
	public static boolean draw(HudCanvas canvas) {
		if (!FfaZoneClient.active()) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		ClientPacketListener connection = mc.getConnection();
		if (mc.player == null || mc.level == null || connection == null) {
			return true;
		}
		String[] header = {tr("tablist.touhoumod.col.rank"), tr("tablist.touhoumod.col.name"),
				tr("tablist.touhoumod.col.character"), tr("tablist.touhoumod.col.level"),
				tr("tablist.touhoumod.col.score"), tr("tablist.touhoumod.col.kd"), tr("tablist.touhoumod.col.ultimate")};
		List<String[]> rows = new ArrayList<>();
		List<int[]> colors = new ArrayList<>();
		List<Boolean> selfRows = new ArrayList<>();
		float time = mc.level.getGameTime() + canvas.partialTick();
		float blink = 0.65f + 0.35f * (float) Math.sin(time / 4f);
		Set<UUID> listed = new HashSet<>();
		for (FfaStatePayload.Player p : FfaZoneClient.players()) {
			listed.add(p.id());
			PlayerStatusPayload.Entry status = LevelClientState.status(p.id());
			String character = status == null ? "-" : PlayerListHud.characterName(status.character());
			String level = status == null ? "-" : "Lv." + status.level();
			String ult = "-";
			boolean ready = false;
			if (status != null && status.ultPercent() >= 0) {
				ready = status.ultReady();
				ult = ready ? "★ " + tr("tablist.touhoumod.ult_ready") : status.ultPercent() + "%";
			}
			String rank = (p.leader() ? "♛ " : "") + p.rank();
			rows.add(new String[]{rank, p.name(), character, level, String.valueOf(p.score()),
					p.kills() + " / " + p.deaths(), ult});
			int ultColor = ready ? argb(ULT_READY_RGB, blink) : ult.equals("-") ? DIM_TEXT : ULT_TEXT;
			colors.add(new int[]{p.leader() ? GOLD : TEXT, p.leader() ? GOLD : TEXT,
					character.equals("-") ? DIM_TEXT : TEXT, LEVEL_TEXT, SCORE_TEXT, TEXT, ultColor});
			selfRows.add(p.id().equals(mc.player.getUUID()));
		}
		List<String> spectators = new ArrayList<>();
		for (PlayerInfo info : connection.getListedOnlinePlayers()) {
			if (!listed.contains(info.getProfile().id())) {
				spectators.add(info.getProfile().name());
			}
		}
		spectators.sort(String.CASE_INSENSITIVE_ORDER);

		int[] widths = new int[header.length];
		for (int i = 0; i < header.length; i++) {
			widths[i] = canvas.textWidth(header[i]);
		}
		for (String[] row : rows) {
			for (int i = 0; i < row.length; i++) {
				widths[i] = Math.max(widths[i], canvas.textWidth(row[i]));
			}
		}
		int width = COLUMN_GAP * (widths.length - 1);
		for (int w : widths) {
			width += w;
		}
		String title = Component.translatable("tablist.touhoumod.ffa", rows.size()).getString();
		String specTitle = Component.translatable("tablist.touhoumod.spectators").getString() + " (" + spectators.size()
				+ ")";
		width = Math.max(width, canvas.textWidth(title));
		for (String s : spectators) {
			width = Math.max(width, canvas.textWidth(s));
		}
		int height = ROW_HEIGHT + SECTION_GAP + HEADER_HEIGHT + rows.size() * ROW_HEIGHT;
		if (!spectators.isEmpty()) {
			height += SECTION_GAP + HEADER_HEIGHT + spectators.size() * ROW_HEIGHT;
		}
		int x = (canvas.width() - width) / 2;
		int y = TOP;
		canvas.fill(x - PADDING, y - PADDING, x + width + PADDING, y + height + PADDING, BACKGROUND);
		int[] headerColors = new int[header.length];
		java.util.Arrays.fill(headerColors, HEADER_TEXT);
		drawColumns(canvas, x, y, widths, header, headerColors);
		y += ROW_HEIGHT + SECTION_GAP;
		y = section(canvas, x, y, width, title, SECTION_RGB);
		for (int i = 0; i < rows.size(); i++) {
			if (selfRows.get(i)) {
				canvas.fill(x - PADDING, y - 1, x + width + PADDING, y + ROW_HEIGHT - 1, ROW_SELF);
			}
			drawColumns(canvas, x, y, widths, rows.get(i), colors.get(i));
			y += ROW_HEIGHT;
		}
		if (!spectators.isEmpty()) {
			y += SECTION_GAP;
			y = section(canvas, x, y, width, specTitle, SPECTATOR_RGB);
			for (String s : spectators) {
				canvas.text(s, x, y, 0xFF000000 | SPECTATOR_RGB);
				y += ROW_HEIGHT;
			}
		}
		return true;
	}

	private static int section(HudCanvas canvas, int x, int y, int width, String title, int rgb) {
		canvas.fill(x - PADDING, y, x + width + PADDING, y + HEADER_HEIGHT - 1, argb(rgb, 0.35f));
		canvas.fill(x - PADDING, y, x - PADDING + 2, y + HEADER_HEIGHT - 1, 0xFF000000 | rgb);
		canvas.text(title, x, y + 2, 0xFF000000 | rgb);
		return y + HEADER_HEIGHT;
	}

	private static void drawColumns(HudCanvas canvas, int x, int y, int[] widths, String[] texts, int[] colors) {
		for (int i = 0; i < widths.length; i++) {
			canvas.text(texts[i], x, y, colors[i]);
			x += widths[i] + COLUMN_GAP;
		}
	}

	private static String tr(String key) {
		return Component.translatable(key).getString();
	}

	private static int argb(int rgb, float alpha) {
		int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
		return (a << 24) | (rgb & 0xFFFFFF);
	}
}

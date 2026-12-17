package com.touhoumod.client.status;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import com.touhoumod.effect.StatusDisplay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.List;

/**
 * 버프창: 내가 지금 받고 있는 모드 효과를 핫바 위 왼쪽(하트, 방어력 줄 위)에 아이콘으로 보여 준다.
 *
 * <ul>
 *   <li>좋은 효과는 초록, 나쁜 효과는 빨간 테두리. 지속 시간이 있는 효과는 아이콘 아래에 남은 초.</li>
 *   <li>탭을 누르고 있으면 세로 목록으로 바뀌어 아이콘 옆에 효과 이름이 보인다.</li>
 *   <li>채팅창 등을 열어 커서가 보일 때 아이콘에 마우스를 올리면 효과 이름이 말풍선으로 보인다.</li>
 * </ul>
 * 어떤 효과가 어떻게 보이는지는 {@link StatusDisplay} (효과 등록 때 정함). 마크 기본 효과 아이콘(오른쪽 위)과는 따로다.
 */
public final class BuffBarHud {
	/** 아이콘 칸 크기 (테두리 포함), 칸 사이 간격, 한 줄 최대 칸 수 (핫바 너비 안). */
	private static final int CELL = 18;
	private static final int GAP = 2;
	private static final int PER_ROW = 9;
	/** 핫바 왼쪽 끝 (화면 가운데 기준). */
	private static final int HOTBAR_HALF_WIDTH = 91;
	/** 남은 시간 글자 줄 높이. */
	private static final int TIMER_HEIGHT = 9;

	private static final int TIMER_TEXT = 0xFFFFFFFF;
	private static final int LIST_BACKGROUND = 0x90000000;

	private BuffBarHud() {
	}

	public static void register() {
		HudRender.register(TouhouMod.id("buff_bar"), BuffBarHud::draw);
	}

	private static void draw(HudCanvas canvas) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || player.isSpectator()) {
			return;
		}
		List<MobEffectInstance> effects = StatusDisplay.visible(player);
		if (effects.isEmpty()) {
			return;
		}
		int left = canvas.width() / 2 - HOTBAR_HALF_WIDTH;
		int bottom = topOfStatusBars(canvas, player) - 2;

		if (mc.options.keyPlayerList.isDown()) {
			drawList(canvas, effects, left, bottom);
			return;
		}

		// 아이콘 줄: 아래 줄부터 채우고, 9개가 넘으면 위로 쌓는다
		int rowHeight = CELL + TIMER_HEIGHT + 1;
		HudCanvas.Cursor cursor = canvas.cursor();
		MobEffectInstance hovered = null;
		for (int i = 0; i < effects.size(); i++) {
			MobEffectInstance instance = effects.get(i);
			int x = left + (i % PER_ROW) * (CELL + GAP);
			int y = bottom - (i / PER_ROW + 1) * rowHeight;
			BuffIcons.draw(canvas, instance.getEffect(), x, y, CELL);
			if (StatusDisplay.showsDuration(instance)) {
				canvas.centeredText(time(instance), x + CELL / 2, y + CELL + 1, TIMER_TEXT);
			}
			if (cursor != null && cursor.x() >= x && cursor.x() < x + CELL && cursor.y() >= y && cursor.y() < y + CELL) {
				hovered = instance;
			}
		}
		if (hovered != null) {
			String name = BuffIcons.name(hovered.getEffect());
			int rgb = BuffIcons.border(hovered.getEffect()) & 0xFFFFFF;
			canvas.tooltip(List.of(new HudCanvas.TextLine(name, rgb)), cursor.x(), cursor.y());
		}
	}

	/** 탭을 누르고 있을 때: 아이콘 + 이름 + 남은 시간을 세로로 (아래에서 위로). */
	private static void drawList(HudCanvas canvas, List<MobEffectInstance> effects, int left, int bottom) {
		int rowHeight = CELL + 1;
		int width = 0;
		for (MobEffectInstance instance : effects) {
			width = Math.max(width, canvas.textWidth(label(instance)));
		}
		int top = bottom - effects.size() * rowHeight;
		canvas.fill(left - 2, top - 2, left + CELL + 4 + width + 3, bottom + 1, LIST_BACKGROUND);
		for (int i = 0; i < effects.size(); i++) {
			MobEffectInstance instance = effects.get(i);
			int y = bottom - (i + 1) * rowHeight;
			BuffIcons.draw(canvas, instance.getEffect(), left, y, CELL);
			canvas.text(label(instance), left + CELL + 4, y + (CELL - canvas.lineHeight()) / 2 + 1,
					BuffIcons.border(instance.getEffect()));
		}
	}

	private static String label(MobEffectInstance instance) {
		String name = BuffIcons.name(instance.getEffect());
		return StatusDisplay.showsDuration(instance) ? name + "  " + time(instance) : name;
	}

	/** 남은 시간: 60초 미만은 "12", 그 이상은 "1:05". */
	private static String time(MobEffectInstance instance) {
		int seconds = (instance.getDuration() + 19) / 20;
		return seconds < 60 ? String.valueOf(seconds) : seconds / 60 + ":" + String.format("%02d", seconds % 60);
	}

	/**
	 * 핫바 위 왼쪽 상태 줄(하트, 방어력)의 맨 위 y. 마크와 같은 계산: 최대 체력 + 흡수 체력이 많으면 하트가 여러 줄이 되고
	 * 줄 간격이 좁아진다. 방어력이 있으면 그 위에 한 줄 더.
	 */
	private static int topOfStatusBars(HudCanvas canvas, LocalPlayer player) {
		int heartsBottomRow = canvas.height() - 39;
		float total = Math.max(player.getMaxHealth(), player.getHealth()) + (float) Math.ceil(player.getAbsorptionAmount());
		int rows = Math.max(1, (int) Math.ceil(total / 2.0f / 10.0f));
		int rowHeight = Math.max(10 - (rows - 2), 3);
		int top = heartsBottomRow - (rows - 1) * rowHeight;
		if (player.getArmorValue() > 0) {
			top -= 10;
		}
		return top;
	}
}

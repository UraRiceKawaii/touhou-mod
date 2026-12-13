package com.touhoumod.client.level;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import com.touhoumod.level.LevelConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * 내 레벨과 경험치: 화면 오른쪽 아래, 궁극기 게이지 바로 위 (핫바 오른쪽).
 * <pre>
 *   Lv.2  60/150   +30 킬
 *   [■■■■■■□□□□]
 *   45/100            ← 궁극기 게이지 숫자 ({@code UltGaugeHud})
 *   [궁극기 게이지]
 * </pre>
 * 만렙이면 "Lv.3 MAX"와 금색으로 가득 찬 바. 경험치를 얻으면 오른쪽에 "+30 킬" 알림이 잠깐 떴다 사라지고,
 * 레벨이 오르면 화면 가운데에 "레벨 업!"이 잠깐 뜬다 (효과음, 파티클은 서버가 보냄).
 */
public final class LevelHud {
	/** 궁극기 게이지와 같은 가로 위치 ({@code UltGaugeHud}의 HOTBAR_HALF_WIDTH + GAP). */
	private static final int LEFT_FROM_CENTER = 91 + 8;
	private static final int BAR_WIDTH = 64;
	private static final int BAR_HEIGHT = 3;
	/** 화면 아래에서 경험치 바 아래쪽까지 (궁극기 게이지 숫자 위). */
	private static final int BAR_BOTTOM = 26;

	private static final int BAR_BACKGROUND = 0xA0000000;
	private static final int BAR_BORDER = 0xFF101010;
	private static final int XP_FILL = 0xFF7CE35A;
	private static final int MAX_FILL = 0xFFFFC21A;
	private static final int LEVEL_TEXT = 0xFFFFE066;
	private static final int XP_TEXT = 0xFFFFFFFF;
	private static final int MAX_TEXT = 0xFFFFC21A;
	private static final int POPUP_TEXT_RGB = 0x9CFF7A;

	/** 경험치 알림이 보이는 틱 수 (마지막 {@link #POPUP_FADE_TICKS}틱 동안 흐려진다). */
	private static final int POPUP_LIFE_TICKS = 45;
	private static final int POPUP_FADE_TICKS = 15;
	/** 알림이 처음 나타날 때 위로 떠오르는 거리. */
	private static final int POPUP_RISE = 4;

	/** "레벨 업!" 표시 시간과 나타나기/사라지기 틱 수. */
	private static final int LEVEL_UP_TICKS = 50;
	private static final int LEVEL_UP_FADE_IN = 5;
	private static final int LEVEL_UP_FADE_OUT = 15;
	private static final float LEVEL_UP_SCALE = 3.0f;
	private static final int LEVEL_UP_RGB = 0xFFD84A;

	private LevelHud() {
	}

	public static void register() {
		HudRender.register(TouhouMod.id("level_hud"), LevelHud::draw);
	}

	private static void draw(HudCanvas canvas) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || !LevelClientState.received()) {
			return;
		}
		float time = mc.level.getGameTime() + canvas.partialTick();
		drawLevelUp(canvas, time);
		if (player.isSpectator()) {
			return;
		}

		int x0 = canvas.width() / 2 + LEFT_FROM_CENTER;
		int x1 = x0 + BAR_WIDTH;
		int y1 = canvas.height() - BAR_BOTTOM;
		int y0 = y1 - BAR_HEIGHT;
		boolean max = LevelClientState.isMax();

		// 바
		canvas.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, BAR_BORDER);
		canvas.fill(x0, y0, x1, y1, BAR_BACKGROUND);
		float fraction = max ? 1f : Math.min(1f, (float) LevelClientState.xp() / Math.max(1, LevelClientState.needed()));
		int filled = Math.round(BAR_WIDTH * fraction);
		if (filled > 0) {
			canvas.fill(x0, y0, x0 + filled, y1, max ? MAX_FILL : XP_FILL);
		}

		// 글자: "Lv.2  60/150" / "Lv.3 MAX"
		int textY = y0 - 2 - canvas.lineHeight();
		String levelText = "Lv." + LevelClientState.level();
		canvas.text(levelText, x0, textY, LEVEL_TEXT);
		int after = x0 + canvas.textWidth(levelText);
		if (max) {
			canvas.text(" MAX", after, textY, MAX_TEXT);
		} else {
			canvas.text("  " + LevelClientState.xp() + "/" + LevelClientState.needed(), after, textY, XP_TEXT);
		}

		// 경험치 알림: 바 오른쪽, 최신 알림이 아래, 오래된 알림이 위로 밀려 올라간다.
		List<LevelClientState.Popup> popups = LevelClientState.popups(mc.level.getGameTime(), POPUP_LIFE_TICKS);
		int line = canvas.lineHeight() + 1;
		int baseY = y1 - canvas.lineHeight();
		for (int i = popups.size() - 1, row = 0; i >= 0; i--, row++) {
			LevelClientState.Popup popup = popups.get(i);
			float age = time - popup.startTick;
			float alpha = age > POPUP_LIFE_TICKS - POPUP_FADE_TICKS
					? Math.max(0f, (POPUP_LIFE_TICKS - age) / POPUP_FADE_TICKS) : 1f;
			if (alpha <= 0.05f) {
				continue;
			}
			int rise = age < 6 ? Math.round(POPUP_RISE * (1f - age / 6f)) : 0;
			String text = "+" + popup.amount + " " + Component.translatable(popup.source.translationKey()).getString();
			canvas.text(text, x1 + 6, baseY - row * line + rise, argb(POPUP_TEXT_RGB, alpha));
		}
	}

	/** 화면 가운데 "레벨 업!" (크게) + "Lv.3  공격력 +30%" (작게). */
	private static void drawLevelUp(HudCanvas canvas, float time) {
		float age = time - LevelClientState.levelUpTick();
		if (age < 0 || age > LEVEL_UP_TICKS) {
			return;
		}
		float alpha = age < LEVEL_UP_FADE_IN ? age / LEVEL_UP_FADE_IN
				: age > LEVEL_UP_TICKS - LEVEL_UP_FADE_OUT ? (LEVEL_UP_TICKS - age) / LEVEL_UP_FADE_OUT : 1f;
		if (alpha <= 0.05f) {
			return;
		}
		// 나타날 때 살짝 크게 시작해서 제자리로
		float pop = age < LEVEL_UP_FADE_IN + 3 ? 1f + 0.25f * (1f - age / (LEVEL_UP_FADE_IN + 3)) : 1f;
		int cx = canvas.width() / 2;
		int y = canvas.height() / 2 - 50;
		canvas.scaledCenteredText(Component.translatable("hud.touhoumod.level_up").getString(), cx, y,
				LEVEL_UP_SCALE * pop, argb(LEVEL_UP_RGB, alpha));
		int level = LevelClientState.level();
		int bonus = (int) Math.round((LevelConfig.attackMultiplier(level) - 1.0) * 100.0);
		int health = (int) Math.round((LevelConfig.healthMultiplier(level) - 1.0) * 100.0);
		canvas.centeredText(Component.translatable("hud.touhoumod.level_up_sub", level, bonus, health).getString(), cx,
				y + Math.round(canvas.lineHeight() * LEVEL_UP_SCALE) + 4, argb(0xFFFFFF, alpha));
	}

	private static int argb(int rgb, float alpha) {
		int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
		return (a << 24) | (rgb & 0xFFFFFF);
	}
}

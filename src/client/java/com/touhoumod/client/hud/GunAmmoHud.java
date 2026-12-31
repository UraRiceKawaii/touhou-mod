package com.touhoumod.client.hud;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.fx.GunEffects;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import com.touhoumod.network.GunStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/**
 * 총 탄 수 ({@code skill.gun}): 화면 오른쪽 아래 구석에 "남은 탄 / 탄창"과 게이지를 그린다.
 * 핫바 오른쪽의 궁극기 게이지, 레벨 바보다 위에 두어 좁은 화면에서도 겹치지 않는다.
 * 왼손 권총(호시노 보조권총)이 있으면 그 위에 한 줄 더 그린다.
 * 장전 중에는 게이지가 장전 진행을 보여 주고 "장전 중"이 뜬다. 탄창 크기가 커진 동안(발포 중독증)은 금색.
 */
public final class GunAmmoHud {
	/** 화면 오른쪽 끝에서 떨어진 거리. */
	private static final int RIGHT = 8;
	/** 화면 아래에서 게이지 아래쪽까지의 거리 (궁극기 게이지, 레벨 바 위). */
	private static final int BOTTOM = 44;
	/** 왼손 권총 줄이 올라가는 높이. */
	private static final int OFFHAND_RISE = 26;
	private static final int BAR_WIDTH = 64;
	private static final int BAR_HEIGHT = 4;
	private static final float TEXT_SCALE = 1.5f;

	private static final int BACKGROUND = 0xA0000000;
	private static final int BORDER = 0xFF101010;
	private static final int FILL = 0xFFFFD84A;
	private static final int LOW_FILL = 0xFFFF5A4A;
	private static final int BIG_FILL = 0xFFFFF3B0;
	private static final int RELOAD_FILL = 0xFF8FD8FF;
	private static final int TEXT = 0xFFFFFFFF;
	private static final int LOW_TEXT = 0xFFFF7A6A;
	private static final int BIG_TEXT = 0xFFFFE066;
	private static final int RELOAD_TEXT = 0xFF8FD8FF;
	/** 남은 탄이 탄창의 이 비율 이하면 빨갛게. */
	private static final double LOW_FRACTION = 0.2;
	/** 이 탄창 크기보다 크면 강화 상태(금색)로 본다. */
	private static final int NORMAL_MAX = 35;

	private GunAmmoHud() {
	}

	public static void register() {
		HudRender.register(TouhouMod.id("gun_ammo"), GunAmmoHud::draw);
	}

	private static void draw(HudCanvas canvas) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || player.isSpectator()) {
			return;
		}
		draw(canvas, GunEffects.state(), BOTTOM);
		draw(canvas, GunEffects.offhandState(), BOTTOM + OFFHAND_RISE);
	}

	private static void draw(HudCanvas canvas, GunStatePayload state, int bottom) {
		if (!state.visible() || state.capacity() <= 0) {
			return;
		}
		int x1 = canvas.width() - RIGHT;
		int x0 = x1 - BAR_WIDTH;
		int barBottom = canvas.height() - bottom;
		int barTop = barBottom - BAR_HEIGHT;
		int cx = (x0 + x1) / 2;

		boolean big = state.capacity() > NORMAL_MAX;
		boolean low = !state.reloading() && state.ammo() <= Math.ceil(state.capacity() * LOW_FRACTION);
		String text;
		int textColor;
		if (state.reloading()) {
			text = Component.translatable("hud.touhoumod.reloading").getString();
			textColor = RELOAD_TEXT;
		} else {
			text = state.ammo() + " / " + state.capacity();
			textColor = big ? BIG_TEXT : low ? LOW_TEXT : TEXT;
		}
		int textY = barTop - 3 - Math.round(canvas.lineHeight() * TEXT_SCALE);
		canvas.scaledCenteredText(text, cx, textY, TEXT_SCALE, textColor);

		canvas.fill(x0 - 1, barTop - 1, x1 + 1, barBottom + 1, BORDER);
		canvas.fill(x0, barTop, x1, barBottom, BACKGROUND);
		double fraction = state.reloading() ? state.reloadProgress() : (double) state.ammo() / state.capacity();
		int fill = state.reloading() ? RELOAD_FILL : big ? BIG_FILL : low ? LOW_FILL : FILL;
		int width = (int) Math.round(BAR_WIDTH * Math.max(0.0, Math.min(1.0, fraction)));
		if (width > 0) {
			canvas.fill(x0, barTop, x0 + width, barBottom, fill);
		}
	}
}

package com.touhoumod.client.status;

import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.effect.StatusDisplay;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;

/** 효과 아이콘 하나 그리기 (버프창, 탭 목록 공용): 어두운 바탕 + 좋은 효과 초록 / 나쁜 효과 빨강 테두리 + 그림. */
public final class BuffIcons {
	public static final int GOOD_BORDER = 0xFF4CD964;
	public static final int BAD_BORDER = 0xFFFF4A4A;
	private static final int BACKGROUND = 0xA0101010;

	private BuffIcons() {
	}

	/** 효과 id → 효과 (없으면 null). */
	public static Holder<MobEffect> effect(Identifier id) {
		return BuiltInRegistries.MOB_EFFECT.get(id).<Holder<MobEffect>>map(reference -> reference).orElse(null);
	}

	/** 테두리 색. */
	public static int border(Holder<MobEffect> effect) {
		return StatusDisplay.isGood(effect) ? GOOD_BORDER : BAD_BORDER;
	}

	/** 효과 이름 (번역됨). */
	public static String name(Holder<MobEffect> effect) {
		return Component.translatable(StatusDisplay.translationKey(effect)).getString();
	}

	/** (x, y)부터 size×size 칸에 테두리 1과 그림을 그린다. */
	public static void draw(HudCanvas canvas, Holder<MobEffect> effect, int x, int y, int size) {
		canvas.fill(x, y, x + size, y + size, BACKGROUND);
		canvas.outline(x, y, x + size, y + size, border(effect));
		canvas.sprite(StatusDisplay.icon(effect), x + 1, y + 1, size - 2, size - 2);
	}
}

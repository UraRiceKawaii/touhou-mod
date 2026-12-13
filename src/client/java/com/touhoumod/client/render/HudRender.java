package com.touhoumod.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.function.Consumer;

/**
 * HUD(화면 위 표시)가 마인크래프트 화면 그리기 API를 쓰는 유일한 곳.
 * <b>마인크래프트 버전이 바뀌어 화면 그리기 API가 달라지면 이 파일만 고치면 된다.</b>
 * (월드 안에 그리는 이펙트는 {@link FxRender}.) HUD 코드는 {@link HudCanvas}만 쓴다.
 *
 * <p>26.3 기준 구현: Fabric {@code HudElementRegistry}로 바닐라 보스바 바로 앞 순서에 등록하고,
 * {@code GuiGraphicsExtractor}로 사각형과 글자를 그린다.
 */
public final class HudRender {
	private HudRender() {
	}

	/** 매 프레임 화면에 painter로 그린다. */
	public static void register(Identifier id, Consumer<HudCanvas> painter) {
		HudElementRegistry.attachElementBefore(VanillaHudElements.BOSS_BAR, id,
				(graphics, delta) -> painter.accept(new Canvas(graphics, delta)));
	}

	private record Canvas(GuiGraphicsExtractor graphics, DeltaTracker delta) implements HudCanvas {
		private static Font font() {
			return Minecraft.getInstance().font;
		}

		@Override
		public int width() {
			return graphics.guiWidth();
		}

		@Override
		public int height() {
			return graphics.guiHeight();
		}

		@Override
		public float partialTick() {
			return delta.getGameTimeDeltaPartialTick(false);
		}

		@Override
		public void fill(int x0, int y0, int x1, int y1, int argb) {
			graphics.fill(x0, y0, x1, y1, argb);
		}

		@Override
		public void text(String text, int x, int y, int argb) {
			graphics.text(font(), text, x, y, argb, true);
		}

		@Override
		public int textWidth(String text) {
			return font().width(text);
		}

		@Override
		public int lineHeight() {
			return font().lineHeight;
		}
	}
}

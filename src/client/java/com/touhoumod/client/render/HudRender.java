package com.touhoumod.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.AttackRange;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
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
				(graphics, delta) -> painter.accept(new Canvas(graphics, delta.getGameTimeDeltaPartialTick(false))));
	}

	/** 매 프레임 painter로 그리되, 조준점, 핫바, 체력 같은 모든 표시보다 아래에 그린다 (조준경). */
	public static void registerBehind(Identifier id, Consumer<HudCanvas> painter) {
		HudElementRegistry.attachElementBefore(VanillaHudElements.MISC_OVERLAYS, id,
				(graphics, delta) -> painter.accept(new Canvas(graphics, delta.getGameTimeDeltaPartialTick(false))));
	}

	/**
	 * 바닐라 탭 플레이어 목록을 painter로 바꾼다. 바닐라 목록은 더 이상 그리지 않는다.
	 * painter가 탭 키 확인까지 직접 한다. 다른 HUD보다 위에 그려지도록 바닐라 목록 자리에 그대로 들어간다.
	 */
	public static void replacePlayerList(Consumer<HudCanvas> painter) {
		HudElementRegistry.replaceElement(VanillaHudElements.PLAYER_LIST,
				original -> (graphics, delta) -> painter.accept(new Canvas(graphics, delta.getGameTimeDeltaPartialTick(false))));
	}

	/** hidden이 참인 동안 바닐라 조준점을 그리지 않는다 (카메라 연출 중 등). */
	public static void hideCrosshairWhen(BooleanSupplier hidden) {
		HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (graphics, delta) -> {
			if (!hidden.getAsBoolean()) {
				original.extractRenderState(graphics, delta);
			}
		});
	}

	/**
	 * custom이 참인 동안 바닐라 조준점 대신 painter로 그린다 (캐릭터별 조준선 등). 거짓이면 원래대로.
	 * 앞서 등록한 조준점 바꾸기({@link #hideCrosshairWhen} 등)는 거짓일 때 그대로 적용된다.
	 */
	public static void replaceCrosshairWhen(BooleanSupplier custom, Consumer<HudCanvas> painter) {
		HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (graphics, delta) -> {
			if (custom.getAsBoolean()) {
				painter.accept(new Canvas(graphics, delta.getGameTimeDeltaPartialTick(false)));
			} else {
				original.extractRenderState(graphics, delta);
			}
		});
	}

	/** 화면 그리기 API를 {@link HudCanvas}로 감싼 것. 결과 화면 등 {@link CanvasScreen}에서도 쓴다. */
	record Canvas(GuiGraphicsExtractor graphics, float partialTick) implements HudCanvas {
		private static final Identifier ATTACK_FULL = Identifier.withDefaultNamespace("hud/crosshair_attack_indicator_full");
		private static final Identifier ATTACK_BACKGROUND =
				Identifier.withDefaultNamespace("hud/crosshair_attack_indicator_background");
		private static final Identifier ATTACK_PROGRESS =
				Identifier.withDefaultNamespace("hud/crosshair_attack_indicator_progress");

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
		public void sprite(Identifier sprite, int x, int y, int width, int height) {
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, width, height);
		}

		@Override
		public double exactWidth() {
			return Minecraft.getInstance().getWindow().getWidth() / (double) Minecraft.getInstance().getWindow().getGuiScale();
		}

		@Override
		public double exactHeight() {
			return Minecraft.getInstance().getWindow().getHeight() / (double) Minecraft.getInstance().getWindow().getGuiScale();
		}

		@Override
		public void sprite(Identifier sprite, double cx, double cy, double size) {
			int unit = 256; // 정수 크기로 그린 뒤 원하는 크기로 줄인다
			graphics.pose().pushMatrix();
			graphics.pose().translate((float) cx, (float) cy);
			graphics.pose().scale((float) (size / unit), (float) (size / unit));
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, -unit / 2, -unit / 2, unit, unit);
			graphics.pose().popMatrix();
		}

		@Override
		public Cursor cursor() {
			Minecraft mc = Minecraft.getInstance();
			if (mc.mouseHandler.isMouseGrabbed()) {
				return null;
			}
			return new Cursor((int) mc.mouseHandler.getScaledXPos(mc.getWindow()),
					(int) mc.mouseHandler.getScaledYPos(mc.getWindow()));
		}

		@Override
		public void tooltip(List<TextLine> lines, int x, int y) {
			if (lines.isEmpty()) {
				return;
			}
			List<Component> components = new ArrayList<>(lines.size());
			for (TextLine line : lines) {
				components.add(Component.literal(line.text()).withColor(line.rgb() & 0xFFFFFF));
			}
			graphics.setComponentTooltipForNextFrame(font(), components, x, y);
		}

		@Override
		public void rect(double cx, double cy, double length, double thickness, double angle, int argb) {
			if (length <= 0.0 || thickness <= 0.0 || (argb >>> 24) == 0) {
				return;
			}
			// 1×1 사각형을 옮기고 돌리고 늘여서 그린다 (화면 그리기는 변환을 그대로 따른다)
			graphics.pose().pushMatrix();
			graphics.pose().translate((float) cx, (float) cy);
			graphics.pose().rotate((float) angle);
			graphics.pose().scale((float) length, (float) thickness);
			graphics.pose().translate(-0.5f, -0.5f);
			graphics.fill(0, 0, 1, 1, argb);
			graphics.pose().popMatrix();
		}

		@Override
		public void attackIndicator(int y) {
			// 26.3 바닐라 Hud.extractCrosshair의 공격 표시 부분과 같다 (위치만 y로)
			Minecraft mc = Minecraft.getInstance();
			LocalPlayer player = mc.player;
			if (player == null || mc.options.attackIndicator().get() != AttackIndicatorStatus.CROSSHAIR) {
				return;
			}
			float strength = player.getAttackStrengthScale(0f);
			boolean full = false;
			if (mc.crosshairPickEntity instanceof LivingEntity && strength >= 1.0f) {
				full = player.getCurrentItemAttackStrengthDelay() > 5.0f && mc.crosshairPickEntity.isAlive();
				AttackRange range = player.getActiveItem().get(DataComponents.ATTACK_RANGE);
				full &= range == null || range.isInRange(player, mc.hitResult.getLocation());
			}
			int x = graphics.guiWidth() / 2 - 8;
			if (full) {
				graphics.blitSprite(RenderPipelines.CROSSHAIR, ATTACK_FULL, x, y, 16, 16);
			} else if (strength < 1.0f) {
				int w = (int) (strength * 17.0f);
				graphics.blitSprite(RenderPipelines.CROSSHAIR, ATTACK_BACKGROUND, x, y, 16, 4);
				graphics.blitSprite(RenderPipelines.CROSSHAIR, ATTACK_PROGRESS, 16, 4, 0, 0, x, y, w, 4);
			}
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

		@Override
		public void scaledCenteredText(String text, int cx, int y, float scale, int argb) {
			graphics.pose().pushMatrix();
			graphics.pose().translate(cx, y);
			graphics.pose().scale(scale, scale);
			graphics.text(font(), text, -font().width(text) / 2, 0, argb, true);
			graphics.pose().popMatrix();
		}
	}
}

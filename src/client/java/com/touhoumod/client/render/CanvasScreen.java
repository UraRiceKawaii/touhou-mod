package com.touhoumod.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * 마우스를 쓸 수 있는 화면(창)을 {@link HudCanvas}로 그린다. 게임은 멈추지 않는다.
 * 화면 API를 쓰는 코드는 {@link HudRender}처럼 여기에만 둔다: <b>마인크래프트 버전이 바뀌면 이 파일만 고치면 된다.</b>
 * 내용은 {@link Content}를 구현해서 {@link #open}에 넘긴다. ESC로 닫힌다.
 */
public final class CanvasScreen extends Screen {
	/** 화면 내용. */
	public interface Content {
		/** 매 프레임 그린다. (mouseX, mouseY) = GUI 좌표 마우스 위치. */
		void draw(HudCanvas canvas, int mouseX, int mouseY);

		/** 매 틱 (게임 틱마다) 불린다. false를 돌려주면 화면이 닫힌다. */
		default boolean tick() {
			return true;
		}

		/** 탭(플레이어 목록 키)을 누르거나(down = true) 뗐을 때. true를 돌려주면 화면이 닫힌다. */
		default boolean playerListKey(boolean down) {
			return false;
		}

		/** 화면이 닫혔을 때 (ESC, 다른 화면으로 바뀜 포함). */
		default void closed() {
		}
	}

	private final Content content;

	private CanvasScreen(Component title, Content content) {
		super(title);
		this.content = content;
	}

	/** 화면을 연다 (열려 있던 다른 화면은 닫힌다). */
	public static void open(Component title, Content content) {
		Minecraft.getInstance().gui.setScreen(new CanvasScreen(title, content));
	}

	/** 지금 열려 있는 화면의 내용이 content인지. */
	public static boolean isShowing(Content content) {
		return Minecraft.getInstance().gui.screen() instanceof CanvasScreen screen && screen.content == content;
	}

	/** 다른 화면(채팅, 인벤토리 등)이 열려 있지 않은지. */
	public static boolean noScreenOpen() {
		return Minecraft.getInstance().gui.screen() == null;
	}

	/** 열려 있는 이 화면을 닫는다. */
	public static void close(Content content) {
		if (isShowing(content)) {
			Minecraft.getInstance().gui.setScreen(null);
		}
	}

	/** 탭(플레이어 목록 키)이 눌려 있는지 (화면이 없을 때). */
	public static boolean playerListKeyDown() {
		return Minecraft.getInstance().options.keyPlayerList.isDown();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		content.draw(new HudRender.Canvas(graphics, partialTick), mouseX, mouseY);
	}

	/** 흐림 효과 없이 게임 화면이 그대로 보이게 한다 (어둡게 하는 것은 내용이 직접). */
	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
	}

	@Override
	public void tick() {
		if (!content.tick()) {
			onClose();
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (minecraft.options.keyPlayerList.matches(event)) {
			if (content.playerListKey(true)) {
				onClose();
			}
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		if (minecraft.options.keyPlayerList.matches(event)) {
			if (content.playerListKey(false)) {
				onClose();
			}
			return true;
		}
		return super.keyReleased(event);
	}

	@Override
	public void removed() {
		super.removed();
		content.closed();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}

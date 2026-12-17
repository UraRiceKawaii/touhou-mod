package com.touhoumod.client.cutscene;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import com.touhoumod.network.UltimateTitlePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * 궁극기 이름 표시 (공통, 컷신이 없거나 컷신 설정이 꺼져 있을 때). 서버가 궁극기를 쓰는 순간 시전자에게만
 * {@link UltimateTitlePayload}를 보내면, 화면 가운데 아래쪽(핫바, 체력 위)에 이름이 컷신과 같은 모양으로 크게 떴다가 사라진다.
 * 컷신 중에는 컷신이 이름을 띄우므로 서버가 이것을 보내지 않는다.
 */
public final class UltimateTitleHud {
	/** 나타나는 시간, 그대로 있는 시간, 사라지는 시간 (틱). */
	private static final float IN_TICKS = 6f;
	private static final float HOLD_TICKS = 30f;
	private static final float OUT_TICKS = 10f;
	/** 화면 아래에서 이만큼(GUI 픽셀) 위에 놓는다 (핫바, 체력, 경험치 막대 위). */
	private static final int BOTTOM_MARGIN = 64;

	private static Component title;
	/** 표시를 시작한 게임 시간 (없으면 -1). */
	private static long start = -1;

	private UltimateTitleHud() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(UltimateTitlePayload.TYPE, (payload, context) -> {
			if (context.client().level != null) {
				title = Component.translatable(payload.titleKey());
				start = context.client().level.getGameTime();
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> start = -1));
		HudRender.register(TouhouMod.id("ultimate_title"), UltimateTitleHud::draw);
	}

	private static void draw(HudCanvas canvas) {
		Minecraft mc = Minecraft.getInstance();
		if (start < 0 || title == null || mc.level == null) {
			return;
		}
		double age = mc.level.getGameTime() - start + canvas.partialTick();
		if (age < 0 || age > IN_TICKS + HOLD_TICKS + OUT_TICKS) {
			start = -1;
			return;
		}
		if (CutsceneDirector.hud(canvas.partialTick()) != null) {
			return; // 혹시 컷신이 같이 돌고 있으면 컷신의 이름만
		}
		float in = CutsceneHud.smooth((float) (age / IN_TICKS));
		float fade = 1f - CutsceneHud.smooth((float) ((age - IN_TICKS - HOLD_TICKS) / OUT_TICKS));
		CutsceneHud.drawTitle(canvas, title.getString(), in, fade, canvas.height() - BOTTOM_MARGIN);
	}
}

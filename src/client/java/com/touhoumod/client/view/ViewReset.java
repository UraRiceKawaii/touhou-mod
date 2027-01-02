package com.touhoumod.client.view;

import com.mojang.blaze3d.platform.InputConstants;
import com.touhoumod.TouhouMod;
import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.drive.DriveClient;
import com.touhoumod.client.mixin.MouseHandlerAccessor;
import com.touhoumod.client.scope.ScopeClient;
import com.touhoumod.network.ViewSyncPayload;
import com.touhoumod.network.ViewSyncRequestPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import org.lwjgl.sdl.SDLMouse;

import java.util.ArrayList;
import java.util.List;

/**
 * 화면 복구: {@code /touhou fixview}와 화면 복구 키(기본 F9, 조작 설정에서 변경)가 같은 일을 한다.
 *
 * <ul>
 *   <li>바로 되돌리는 것: 카메라 연출과 점령, 방패, 집중 돌파 시점, 조준경 확대와 감도, 시네마틱 카메라, 카메라 주인, 1인칭,
 *       눌린 채 남은 키(실제로 누르고 있는 키는 그대로), 마우스 입력(놓았다 다시 잡음).</li>
 *   <li>서버에 다시 물어보는 것: 상태 효과와 점령 시점. 서버에 없는데 내 화면에만 남은 효과(시야 잠금 등)만 지운다.
 *       기절처럼 진짜로 걸린 효과와 그 시점(방어태세 강화 등)은 풀리지 않는다.</li>
 * </ul>
 * 쓸 때마다 되돌리기 전 상태와 되돌린 것을 로그에 남긴다.
 */
public final class ViewReset {
	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(TouhouMod.id("main"));
	private static final KeyMapping KEY = new KeyMapping("key.touhoumod.fixview", InputConstants.KEY_F9, CATEGORY);

	private ViewReset() {
	}

	public static void register() {
		KeyMappingHelper.registerKeyMapping(KEY);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			boolean pressed = false;
			while (KEY.consumeClick()) {
				pressed = true;
			}
			if (pressed && mc.player != null) {
				reset(mc, "키");
				if (ClientPlayNetworking.canSend(ViewSyncRequestPayload.TYPE)) {
					ClientPlayNetworking.send(new ViewSyncRequestPayload());
				}
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(ViewSyncPayload.TYPE, (payload, context) -> {
			if (payload.reset()) {
				reset(context.client(), "명령어");
			}
			removeStale(context.client().player, payload);
		});
	}

	private static void reset(Minecraft mc, String source) {
		String before = ViewWatch.describe(mc);
		List<String> done = new ArrayList<>();

		String camera = CameraControl.reset();
		if (!camera.equals("없음")) {
			done.add("카메라 덮어쓰기(" + camera + ")");
		}
		if (ScopeClient.reset(mc)) {
			done.add("조준경 확대와 감도");
		}
		DriveClient.keepCamera();
		if (mc.options.smoothCamera) {
			mc.options.smoothCamera = false;
			done.add("시네마틱 카메라");
		}
		if (!mc.player.isSpectator() && mc.getCameraEntity() != mc.player) {
			mc.setCameraEntity(mc.player);
			done.add("카메라 주인");
		}
		if (!mc.options.getCameraType().isFirstPerson()) {
			done.add("시점(" + mc.options.getCameraType() + ")");
			mc.options.setCameraType(CameraType.FIRST_PERSON);
		}
		List<String> keys = releaseStuckKeys(mc);
		if (!keys.isEmpty()) {
			done.add("눌린 채 남은 키" + keys);
		}
		resetMouse(mc);
		done.add("마우스 입력");

		TouhouMod.LOGGER.info("[화면 복구] {} | 되돌린 것: {} | 되돌리기 전: {}", source, done, before);
		mc.player.sendOverlayMessage(Component.translatable("message.touhoumod.fixview"));
	}

	/** 눌린 것으로 되어 있지만 실제로는 누르고 있지 않은 키를 뗀다. 켜 둔 토글(웅크리기 전환 등)은 그대로다. */
	private static List<String> releaseStuckKeys(Minecraft mc) {
		int buttons = SDLMouse.SDL_GetMouseState(null, null);
		List<String> released = new ArrayList<>();
		for (KeyMapping key : mc.options.keyMappings) {
			if (!key.isDown()) {
				continue;
			}
			InputConstants.Key bound = KeyMappingHelper.getBoundKeyOf(key);
			boolean held = bound.getType() == InputConstants.Type.MOUSE
					? (buttons & 1 << bound.getValue() - 1) != 0
					: bound.getValue() > 0 && InputConstants.isKeyDown(bound.getValue());
			if (!held) {
				key.setDown(false);
				if (!key.isDown()) {
					released.add(key.getName());
				}
			}
		}
		return released;
	}

	/** 쌓인 마우스 이동량과 부드러운 회전을 비운다. 시점이 바뀔 때 앞 시점의 회전이 이어지지 않게. */
	public static void flushMouse(Minecraft mc) {
		MouseHandlerAccessor mouse = (MouseHandlerAccessor) mc.mouseHandler;
		mouse.touhoumod$setAccumulatedDX(0.0);
		mouse.touhoumod$setAccumulatedDY(0.0);
		mouse.touhoumod$smoothTurnX().reset();
		mouse.touhoumod$smoothTurnY().reset();
	}

	/** 마우스 회전을 비우고({@link #flushMouse}), 게임 화면이면 마우스를 놓았다 다시 잡아 이동 신호를 새로 받는다. */
	private static void resetMouse(Minecraft mc) {
		flushMouse(mc);
		if (mc.gui.screen() == null && mc.isWindowActive()) {
			mc.mouseHandler.releaseMouse();
			mc.mouseHandler.grabMouse();
		}
	}

	/** 서버에는 없고 내 화면에만 남은 효과를 지운다. 진짜 효과는 서버가 이어서 다시 보낸다. */
	private static void removeStale(LocalPlayer player, ViewSyncPayload payload) {
		List<String> removed = new ArrayList<>();
		for (Holder<MobEffect> effect : List.copyOf(player.getActiveEffectsMap().keySet())) {
			if (!payload.effects().contains(BuiltInRegistries.MOB_EFFECT.getKey(effect.value()))) {
				player.removeEffectNoUpdate(effect);
				removed.add(effect.getRegisteredName());
			}
		}
		TouhouMod.LOGGER.info("[화면 복구] 서버 상태 확인: 지운 효과 {}, 걸려 있는 효과 {}", removed, payload.effects());
	}
}

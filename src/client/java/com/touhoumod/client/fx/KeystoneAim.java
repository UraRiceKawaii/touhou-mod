package com.touhoumod.client.fx;

import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.item.SkillItem;
import com.touhoumod.network.KeystoneAimPayload;
import com.touhoumod.network.KeystoneReleasePayload;
import com.touhoumod.skill.tenshi.KeystoneSkill;
import com.touhoumod.skill.tenshi.KeystoneTuning;
import com.touhoumod.util.Ticks;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * 텐시 "요석"의 위치 표시. 충전 중인 본인 화면에만 보인다.
 *
 * <p>서버가 보내 주는 위치를 그리면 1초에 20번만 움직이고 지연만큼 늦으므로, 여기서 매 프레임 계산해 그린다. 떼는 순간 마지막으로 그린
 * 조준을 서버에 보내고({@link #release}), 서버는 그 값을 같은 계산({@link KeystoneSkill#spot})에 넣어 기둥을 세운다.
 */
public final class KeystoneAim {
	/** 지금 충전 번호. 표시하지 않으면 {@link KeystoneAimPayload#HIDE}. */
	private static int castId = KeystoneAimPayload.HIDE;
	/** 이번 충전이 쓰는 충전 시간과 사거리 (서버가 충전을 시작할 때 보낸 값). */
	private static KeystoneTuning tuning = KeystoneTuning.current();
	/** 클라이언트 틱 수와, 표시를 처음 그린 시각 (틱, 아직이면 NaN). */
	private static long ticks;
	private static double startedAt;
	/** 마지막으로 그린 조준. 아직 그리지 않았으면 null. */
	private static KeystoneReleasePayload shown;

	private KeystoneAim() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(KeystoneAimPayload.TYPE, (payload, context) -> {
			tuning = payload.tuning();
			start(payload.castId());
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
				client.execute(() -> start(KeystoneAimPayload.HIDE)));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (!client.isPaused()) {
				ticks++;
			}
		});
		FxRender.register(KeystoneAim::render);
	}

	private static void start(int id) {
		castId = id;
		startedAt = Double.NaN;
		shown = null;
	}

	/** 우클릭을 떼기 직전 (떼었다는 패킷보다 먼저): 마지막으로 그린 조준을 서버에 알리고 표시를 지운다. */
	public static void release() {
		if (shown != null && ClientPlayNetworking.canSend(KeystoneReleasePayload.TYPE)) {
			ClientPlayNetworking.send(shown);
		}
		start(KeystoneAimPayload.HIDE);
	}

	private static void render(FxFrame frame) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (castId == KeystoneAimPayload.HIDE || player == null || !player.isUsingItem()
				|| !(player.getUseItem().getItem() instanceof SkillItem item)
				|| !(item.skill() instanceof KeystoneSkill skill)) {
			return;
		}
		double now = ticks + frame.partialTick();
		if (Double.isNaN(startedAt)) {
			startedAt = now;
		}
		Vec3 origin = player.getPosition(frame.partialTick());
		float yaw = player.getYRot();
		double range = tuning.rangeAfter((now - startedAt) / Ticks.PER_SECOND);
		shown = new KeystoneReleasePayload(castId, origin, yaw, range);
		Vec3 base = skill.spot(player, origin, yaw, range);
		if (base != null) {
			LandingPreview.draw(frame, base, skill.stats().diameter() / 2.0);
		}
	}
}

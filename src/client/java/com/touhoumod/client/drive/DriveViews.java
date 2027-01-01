package com.touhoumod.client.drive;

import com.touhoumod.client.fx.StatusMarkersClient;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.network.DriveView;
import com.touhoumod.network.DriveViewPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;

/**
 * 주행 중인 모든 휠체어의 모습 (차체 방향, 가는 방향, 기울기). 내 것은 물리에서 바로, 다른 플레이어 것은 서버가 전해 준 것을 쓴다.
 * 매 틱 오는 값을 조금씩 따라가 패킷이 늦거나 몰려 와도 떨리지 않는다.
 */
public final class DriveViews {
	/** 다른 플레이어의 모습이 한 틱에 새 값으로 다가가는 비율. */
	private static final float FOLLOW = 0.5f;

	private static final class Shown {
		DriveView target;
		DriveView previous;
		DriveView current;
		final boolean local;

		Shown(DriveView view, boolean local) {
			this.target = view;
			this.previous = view;
			this.current = view;
			this.local = local;
		}
	}

	private static final Map<Integer, Shown> SHOWN = new HashMap<>();

	private DriveViews() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(DriveViewPayload.TYPE, (payload, context) -> {
			if (isDriving(payload.entityId())) {
				accept(payload.entityId(), payload.view());
			}
		});
		DriveFx.register();
		ClientTickEvents.END_CLIENT_TICK.register(DriveViews::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(SHOWN::clear));
	}

	private static boolean isDriving(int entityId) {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && mc.player.getId() == entityId ? DriveClient.driving()
				: StatusMarkersClient.holders(ModEffects.DRIVING).contains(entityId);
	}

	static void startLocal(int entityId, DriveView view) {
		SHOWN.put(entityId, new Shown(view, true));
	}

	static void accept(int entityId, DriveView view) {
		Shown shown = SHOWN.computeIfAbsent(entityId, id -> new Shown(view, false));
		shown.target = view;
		if (shown.local) {
			shown.previous = shown.current;
			shown.current = view;
		}
	}

	private static void tick(Minecraft mc) {
		if (mc.isPaused()) {
			return;
		}
		SHOWN.keySet().removeIf(id -> {
			boolean gone = !isDriving(id) || mc.level == null || mc.level.getEntity(id) == null;
			if (gone) {
				DriveFx.forget(id);
			}
			return gone;
		});
		for (Map.Entry<Integer, Shown> entry : SHOWN.entrySet()) {
			Shown shown = entry.getValue();
			if (!shown.local) {
				shown.previous = shown.current;
				shown.current = lerp(FOLLOW, shown.current, shown.target);
			}
			if (mc.level.getEntity(entry.getKey()) instanceof LivingEntity living) {
				// 몸도 차체를 따라 돈다 (평소 모습으로 돌아갈 때도 그 방향에서 이어진다)
				living.yBodyRotO = shown.previous.heading();
				living.yBodyRot = shown.current.heading();
				DriveFx.tick(living, shown.current);
			}
		}
	}

	/** 지금 그릴 모습. 주행 중이 아니면 null. */
	public static DriveView get(Entity entity, float partialTick) {
		Shown shown = SHOWN.get(entity.getId());
		return shown == null ? null : lerp(partialTick, shown.previous, shown.current);
	}

	private static DriveView lerp(float k, DriveView a, DriveView b) {
		return new DriveView(Mth.rotLerp(k, a.heading(), b.heading()), Mth.rotLerp(k, a.course(), b.course()),
				Mth.lerp(k, a.tilt(), b.tilt()), b.drifting(), b.boosting(), b.braking());
	}
}

package com.touhoumod.client.fx;

import com.touhoumod.effect.ModEffects;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

import java.util.HashMap;
import java.util.Map;

/**
 * 양손 총의 3인칭 장전 모션: 장전하는 동안(아이템 잠금 효과) 두 팔과 총이 함께 아래로 내려갔다가 끝나면 함께 올라온다.
 * 팔 각도는 {@code mixin/PlayerModelMixin}이 적용한다. 1인칭은 {@code FirstPersonReloadMixin}이 한다.
 */
public final class GunReloadPose {
	/** 다 내렸을 때 팔이 뒤로 젖혀지는 각도 (라디안). 총구가 아래를 향한다. */
	private static final float LOWERED_ANGLE = 0.75f;
	/** 다 내리거나 올리는 데 걸리는 시간 (틱). */
	private static final double MOVE_TICKS = 4.0;

	/** 엔티티 id → {내려간 정도 0~1, 마지막으로 계산한 시간}. */
	private static final Map<Integer, double[]> POSES = new HashMap<>();

	private GunReloadPose() {
	}

	public static void register() {
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(POSES::clear));
	}

	/** 양손 총을 든 플레이어를 그릴 때마다 부른다. */
	public static void update(int entityId, float partialTick) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}
		double now = level.getGameTime() + partialTick;
		boolean reloading = StatusMarkersClient.holders(ModEffects.ITEM_LOCK).contains(entityId);
		double[] pose = POSES.get(entityId);
		if (pose == null) {
			if (reloading) {
				POSES.put(entityId, new double[] {0.0, now});
			}
			return;
		}
		double step = Math.max(0.0, now - pose[1]) / MOVE_TICKS;
		pose[0] = reloading ? Math.min(1.0, pose[0] + step) : Math.max(0.0, pose[0] - step);
		pose[1] = now;
		if (!reloading && pose[0] <= 0.0) {
			POSES.remove(entityId);
		}
	}

	/** 총을 내려놓거나 다른 아이템을 들었다. */
	public static void clear(int entityId) {
		POSES.remove(entityId);
	}

	/** 팔에 더할 각도 (라디안). 장전 중이 아니면 0. */
	public static float angle(int entityId) {
		double[] pose = POSES.get(entityId);
		return pose == null ? 0f : (float) (LOWERED_ANGLE * pose[0]);
	}
}

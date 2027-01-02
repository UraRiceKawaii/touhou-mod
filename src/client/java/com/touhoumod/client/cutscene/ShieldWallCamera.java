package com.touhoumod.client.cutscene;

import com.touhoumod.client.fx.ShieldWallEffect;
import com.touhoumod.effect.ModEffects;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 방어태세 강화 시점: 내가 방패를 세운 동안 내 화면만 뒤쪽 위에서 비스듬히 내려다보는 3인칭.
 *
 * <ul>
 *   <li>카메라는 플레이어를 따라 움직이지만 방향은 방패 방향으로 고정된다. 블록에 막히면 플레이어 쪽으로 당겨진다.</li>
 *   <li>방패 이펙트나 방패 효과 중 하나라도 사라지면 (시간 끝, 해제, 죽음, 게임 끝, 접속 끊김) 끝난다.</li>
 *   <li>플레이어의 시점 설정(F5)은 건드리지 않으므로 끝나면 원래 시점으로 돌아간다. 도중에 F5를 눌렀으면 되돌려 놓는다.</li>
 * </ul>
 */
public final class ShieldWallCamera {
	// ===================== 카메라 위치 (여기 숫자만 바꾸면 된다) =====================

	/** 플레이어 뒤로 떨어진 거리 (블록). */
	public static final double DISTANCE = 5.0;
	/** 플레이어 발에서 위로 올라간 높이 (블록). */
	public static final double HEIGHT = 3.0;
	/** 내려다보는 각도 (도). */
	public static final float PITCH = 14f;

	/** 원래 시점에서 바뀌는 시간과 돌아가는 시간 (틱). */
	private static final double BLEND_TICKS = 5.0;
	/** 이 비율보다 3인칭에 가까우면 내 캐릭터 모습을 그린다. */
	private static final double DETACH_WEIGHT = 0.1;

	private static final CameraCollision COLLISION = new CameraCollision();
	/** 지금 (또는 마지막) 방패의 방향. */
	private static float yaw;
	private static double weight;
	private static double lastTime;
	private static ClientLevel lastLevel;
	/** 방패를 세우기 전의 시점 (세우는 중이 아니면 null). */
	private static CameraType before;

	private ShieldWallCamera() {
	}

	public static void register() {
		// 월드를 나간 뒤에는 카메라 계산이 불리지 않으므로 시점 설정은 틱에서 되돌린다
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			boolean active = facing(client.player) != null;
			if (active && before == null) {
				before = client.options.getCameraType();
			} else if (!active && before != null) {
				client.options.setCameraType(before);
				before = null;
			}
		});
	}

	/** 내가 방패를 세운 중이면 방패 방향, 아니면 null. */
	private static Float facing(LocalPlayer player) {
		return player == null || player.isDeadOrDying() || player.isRemoved() || !player.hasEffect(ModEffects.SHIELD_WALL)
				|| Minecraft.getInstance().getCameraEntity() != player ? null : ShieldWallEffect.facing(player.getId());
	}

	static boolean isActive() {
		return weight > 0.0;
	}

	/** 시점을 바로 놓는다. 방패를 정말 세운 중이면 다시 이어진다. */
	static void reset() {
		weight = 0.0;
		before = null;
	}

	static boolean isDetached() {
		return weight > DETACH_WEIGHT;
	}

	/** 카메라 믹스인이 매 프레임 부른다. @return 덮어쓸 카메라, 방패 시점이 아니면 null */
	static CutsceneDirector.CameraPose cameraPose(float partialTick, Vec3 vanillaPos, float vanillaYaw, float vanillaPitch) {
		LocalPlayer player = Minecraft.getInstance().player;
		ClientLevel level = Minecraft.getInstance().level;
		if (player == null || level == null || level != lastLevel || player.isDeadOrDying()
				|| Minecraft.getInstance().getCameraEntity() != player) {
			weight = 0.0;
			lastLevel = level;
			lastTime = level == null ? 0.0 : level.getGameTime() + partialTick;
			return null;
		}
		double now = level.getGameTime() + partialTick;
		double step = Math.max(0.0, now - lastTime) / BLEND_TICKS;
		lastTime = now;
		Float facing = facing(player);
		if (facing != null) {
			if (weight <= 0.0) {
				COLLISION.reset();
			}
			yaw = facing;
			weight = Math.min(1.0, weight + step);
		} else {
			weight = Math.max(0.0, weight - step);
		}
		if (weight <= 0.0) {
			return null;
		}
		double k = weight * weight * (3.0 - 2.0 * weight);
		Vec3 desired = player.getPosition(partialTick).subtract(Vec3.directionFromRotation(0f, yaw).scale(DISTANCE))
				.add(0.0, HEIGHT, 0.0);
		Vec3 camera = COLLISION.resolve(level, player, player.getEyePosition(partialTick), desired, now);
		return new CutsceneDirector.CameraPose(isDetached() ? vanillaPos.lerp(camera, k) : null,
				vanillaYaw + Mth.wrapDegrees(yaw - vanillaYaw) * (float) k, Mth.lerp((float) k, vanillaPitch, PITCH));
	}
}

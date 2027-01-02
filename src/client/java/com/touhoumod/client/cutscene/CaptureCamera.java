package com.touhoumod.client.cutscene;

import com.touhoumod.network.CaptureViewPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 점령 시점: 점령 시도 중 내 화면만 3인칭 (서버가 {@link CaptureViewPayload}로 시작 / 끝을 알려 줌).
 *
 * <ul>
 *   <li>카메라는 플레이어 대각선 뒤쪽 옆, 조금 위. 처음에는 플레이어와 기둥이 함께 보이는 방향을 바라본다.</li>
 *   <li>마우스를 움직이면 (플레이어가 고개를 돌린 만큼) 카메라가 플레이어 주변을 돌아 주변을 둘러볼 수 있다.</li>
 *   <li>시작과 끝은 1인칭과 부드럽게 섞인다. 끝 패킷을 받으면 바로 1인칭으로 돌아가기 시작한다.</li>
 *   <li>카메라는 블록 안으로 들어가지 않는다 ({@link CameraCollision}).</li>
 * </ul>
 * 카메라 거리, 높이는 {@link #DISTANCE}, {@link #HEIGHT}, {@link #SIDE}에서 바꾼다.
 */
public final class CaptureCamera {
	// ===================== 카메라 거리, 높이 (여기 숫자만 바꾸면 된다) =====================

	/** 플레이어 눈에서 카메라까지 뒤로 떨어진 거리 (블록). 클수록 플레이어, 기둥, 바닥 원이 넓게 보인다. */
	public static final double DISTANCE = 8.0;
	/** 카메라가 눈보다 위로 올라간 높이 (블록). */
	public static final double HEIGHT = 1.6;
	/** 오른쪽으로 비켜선 거리 (블록). 플레이어가 화면 왼쪽에 서서 앞이 잘 보인다. 0이면 바로 뒤. */
	public static final double SIDE = 2.4;

	// ===================== 방향, 전환 =====================

	/** 처음 카메라 방향: 기둥 쪽에서 왼쪽으로 돌린 각도 (도). 기둥이 플레이어 오른쪽에 보인다. */
	private static final float START_YAW_OFFSET = -15f;
	/** 처음 카메라가 내려다보는 각도 (도). */
	private static final float START_PITCH = 25f;
	/** 카메라가 위아래로 돌 수 있는 범위 (도, 음수 = 올려다봄). */
	private static final float MIN_PITCH = -40f;
	private static final float MAX_PITCH = 70f;
	/** 1인칭 ↔ 점령 시점으로 바뀌는 시간 (틱). */
	private static final double BLEND_IN_TICKS = 6.0;
	private static final double BLEND_OUT_TICKS = 6.0;
	/** 이 비율보다 3인칭에 가까우면 내 캐릭터 모습을 그린다 (1인칭 근처에서는 머리 안이 보이지 않게). */
	private static final double DETACH_WEIGHT = 0.1;

	/** 진행 중인 점령 시점. exitTime이 NaN이 아니면 1인칭으로 돌아가는 중. */
	private static final class View {
		final int zoneId;
		final ClientLevel level;
		final int playerId;
		final double startTime;
		final float startPlayerYaw;
		final float startPlayerPitch;
		final float startOrbitYaw;
		/** 시작할 때 이미 섞여 있던 비율 (돌아가는 중에 다시 시작한 경우). */
		final double startWeight;
		double exitTime = Double.NaN;
		double exitWeight;
		double lastWeight;

		View(int zoneId, ClientLevel level, int playerId, double startTime, float startPlayerYaw,
				float startPlayerPitch, float startOrbitYaw, double startWeight) {
			this.zoneId = zoneId;
			this.level = level;
			this.playerId = playerId;
			this.startTime = startTime;
			this.startPlayerYaw = startPlayerYaw;
			this.startPlayerPitch = startPlayerPitch;
			this.startOrbitYaw = startOrbitYaw;
			this.startWeight = startWeight;
		}
	}

	private static View view;
	private static final CameraCollision COLLISION = new CameraCollision();
	private static float lastPartialTick;

	private CaptureCamera() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(CaptureViewPayload.TYPE, (payload, context) -> {
			if (payload.active()) {
				start(context.client(), payload);
			} else {
				stop();
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> view = null));
	}

	private static void start(Minecraft client, CaptureViewPayload payload) {
		LocalPlayer player = client.player;
		ClientLevel level = client.level;
		if (player == null || level == null) {
			return;
		}
		double now = level.getGameTime() + lastPartialTick;
		double weight = 0.0;
		View old = current();
		if (old != null) {
			weight = old.lastWeight;
		} else {
			COLLISION.reset();
		}
		Vec3 toPillar = payload.pillar().subtract(player.position());
		float yawToPillar = toPillar.horizontalDistanceSqr() < 1.0E-4 ? player.getYRot()
				: (float) (Mth.atan2(toPillar.z, toPillar.x) * Mth.RAD_TO_DEG) - 90f;
		view = new View(payload.zoneId(), level, player.getId(), now, player.getYRot(), player.getXRot(),
				yawToPillar + START_YAW_OFFSET, weight);
		view.lastWeight = weight;
	}

	/** 점령이 끝났다: 지금부터 부드럽게 1인칭으로 돌아간다. */
	private static void stop() {
		View v = current();
		if (v != null && Double.isNaN(v.exitTime)) {
			v.exitTime = v.level.getGameTime() + lastPartialTick;
			v.exitWeight = v.lastWeight;
		}
	}

	/** 점령 중인 점령지 번호 (점령 시점이 아니거나 1인칭으로 돌아가는 중이면 -1). HUD 게이지용. */
	public static int capturingZone() {
		View v = current();
		return v != null && Double.isNaN(v.exitTime) ? v.zoneId : -1;
	}

	static boolean isActive() {
		return current() != null;
	}

	static void reset() {
		view = null;
	}

	/** 마지막 프레임에 카메라가 몸 밖에 있었는지 (손, 조준점을 숨기는 데 쓴다). */
	public static boolean isDetached() {
		View v = current();
		return v != null && v.lastWeight > DETACH_WEIGHT;
	}

	/**
	 * 카메라 믹스인이 매 프레임 부른다. 1인칭 카메라(바닐라 값)와 점령 시점 카메라를 비율대로 섞는다.
	 *
	 * @return 덮어쓸 카메라, 점령 시점이 아니면 null
	 */
	static CutsceneDirector.CameraPose cameraPose(float partialTick, Vec3 vanillaPos, float yaw, float pitch) {
		lastPartialTick = partialTick;
		View v = current();
		if (v == null) {
			return null;
		}
		double now = v.level.getGameTime() + partialTick;
		double weight;
		if (Double.isNaN(v.exitTime)) {
			double t = smooth((now - v.startTime) / BLEND_IN_TICKS);
			weight = v.startWeight + (1.0 - v.startWeight) * t;
		} else {
			weight = v.exitWeight * (1.0 - smooth((now - v.exitTime) / BLEND_OUT_TICKS));
			if (weight <= 1.0E-3) {
				view = null;
				return null;
			}
		}
		v.lastWeight = weight;

		LocalPlayer player = Minecraft.getInstance().player;
		float orbitYaw = v.startOrbitYaw + (player.getViewYRot(partialTick) - v.startPlayerYaw);
		float orbitPitch = Mth.clamp(START_PITCH + (player.getViewXRot(partialTick) - v.startPlayerPitch),
				MIN_PITCH, MAX_PITCH);
		Vec3 forward = Vec3.directionFromRotation(orbitPitch, orbitYaw);
		float yawRad = orbitYaw * Mth.DEG_TO_RAD;
		Vec3 right = new Vec3(-Mth.cos(yawRad), 0.0, -Mth.sin(yawRad));
		Vec3 eye = player.getEyePosition(partialTick);
		Vec3 desired = eye.subtract(forward.scale(DISTANCE)).add(right.scale(SIDE)).add(0.0, HEIGHT, 0.0);
		Vec3 camera = COLLISION.resolve(v.level, player, eye, desired, now);

		Vec3 position = vanillaPos.lerp(camera, weight);
		float blendedYaw = yaw + Mth.wrapDegrees(orbitYaw - yaw) * (float) weight;
		float blendedPitch = Mth.lerp((float) weight, pitch, orbitPitch);
		return new CutsceneDirector.CameraPose(weight > DETACH_WEIGHT ? position : null, blendedYaw, blendedPitch);
	}

	/** 유효한 점령 시점 (죽었거나 월드가 바뀌었으면 바로 끝낸다). */
	private static View current() {
		View v = view;
		if (v == null) {
			return null;
		}
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null || client.level != v.level || player.getId() != v.playerId || player.isDeadOrDying()
				|| player.isRemoved() || client.getCameraEntity() != player) {
			view = null;
			return null;
		}
		return v;
	}

	private static double smooth(double t) {
		t = Math.max(0.0, Math.min(1.0, t));
		return t * t * (3.0 - 2.0 * t);
	}
}

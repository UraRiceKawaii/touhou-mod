package com.touhoumod.client.cutscene;

import com.touhoumod.client.scope.ScopeClient;
import net.minecraft.world.phys.Vec3;

/**
 * 카메라 믹스인이 부르는 유일한 입구. 궁극기 연출({@link CutsceneDirector})이 점령 시점({@link CaptureCamera})보다 먼저다.
 */
public final class CameraControl {
	private CameraControl() {
	}

	public static void register() {
		CutsceneDirector.register();
		CaptureCamera.register();
		ShieldWallCamera.register();
	}

	/**
	 * 바닐라가 카메라를 정한 직후 부른다.
	 *
	 * @return 덮어쓸 카메라 (위치가 null이면 위치는 그대로), 바꿀 것이 없으면 null
	 */
	public static CutsceneDirector.CameraPose cameraPose(float partialTick, Vec3 vanillaPos, float yaw, float pitch) {
		CutsceneDirector.CameraPose pose = CutsceneDirector.cameraPose(partialTick, yaw, pitch);
		CutsceneDirector.CameraPose capture = CaptureCamera.cameraPose(partialTick, vanillaPos, yaw, pitch);
		CutsceneDirector.CameraPose shield = ShieldWallCamera.cameraPose(partialTick, vanillaPos, yaw, pitch);
		return pose != null ? pose : capture != null ? capture : shield;
	}

	/** 시야각 (연출 중이 아니면 바닐라 값 그대로). */
	public static float fov(float partialTick, float vanillaFov) {
		return CutsceneDirector.fov(partialTick, ScopeClient.fov(vanillaFov));
	}

	/** 지금 카메라가 몸 밖에 있는지: 1인칭 손, 조준점을 숨기고, 내 이펙트를 반투명하지 않게 그린다. */
	public static boolean isDetached() {
		return CutsceneDirector.isCinematic() || CaptureCamera.isDetached() || ShieldWallCamera.isDetached();
	}
}

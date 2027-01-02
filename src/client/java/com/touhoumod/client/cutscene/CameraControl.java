package com.touhoumod.client.cutscene;

import com.touhoumod.client.scope.ScopeClient;
import net.minecraft.world.phys.Vec3;

/**
 * 카메라 믹스인이 부르는 유일한 입구. 궁극기 연출({@link CutsceneDirector})이 점령 시점({@link CaptureCamera})보다 먼저다.
 */
public final class CameraControl {
	/** 지난 프레임에 실제로 보인 카메라 (다음 시점이 여기서부터 이어진다). */
	private static CutsceneDirector.CameraPose shown;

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
		CutsceneDirector.CameraPose breakthrough = BreakthroughCamera.cameraPose(partialTick, vanillaPos, yaw, pitch, shown);
		CutsceneDirector.CameraPose result = pose != null ? pose : breakthrough != null ? breakthrough
				: capture != null ? capture : shield;
		shown = result == null ? new CutsceneDirector.CameraPose(vanillaPos, yaw, pitch)
				: result.position() != null ? result : new CutsceneDirector.CameraPose(vanillaPos, result.yaw(), result.pitch());
		return result;
	}

	/** 지금 카메라를 덮어쓰는 것의 이름 (로그용). 없으면 "없음". */
	public static String source() {
		return CutsceneDirector.isRunning() ? "궁극기 연출" : CaptureCamera.isActive() ? "점령 시점"
				: ShieldWallCamera.isActive() ? "방패 시점" : BreakthroughCamera.isActive() ? "집중 돌파 시점" : "없음";
	}

	/** 화면 복구: 덮어쓰는 카메라를 모두 바로 놓는다. 놓은 것의 이름을 돌려준다. */
	public static String reset() {
		String source = source();
		CutsceneDirector.reset();
		CaptureCamera.reset();
		ShieldWallCamera.reset();
		BreakthroughCamera.reset();
		return source;
	}

	/** 시야각 (연출 중이 아니면 바닐라 값 그대로). */
	public static float fov(float partialTick, float vanillaFov) {
		return CutsceneDirector.fov(partialTick, ScopeClient.fov(vanillaFov));
	}

	/** 지금 카메라가 몸 밖에 있는지: 1인칭 손, 조준점을 숨기고, 내 이펙트를 반투명하지 않게 그린다. */
	public static boolean isDetached() {
		return CutsceneDirector.isCinematic() || CaptureCamera.isDetached() || ShieldWallCamera.isDetached()
				|| BreakthroughCamera.isDetached();
	}
}

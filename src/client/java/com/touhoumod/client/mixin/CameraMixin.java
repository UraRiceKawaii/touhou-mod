package com.touhoumod.client.mixin;

import com.touhoumod.client.drive.DriveClient;
import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.cutscene.CutsceneDirector;
import com.touhoumod.client.view.ViewWatch;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 궁극기 카메라 연출, 점령 시점 ({@link CameraControl}): 바닐라가 카메라 위치와 방향을 정한 직후에 덮어쓰고,
 * 시야각도 바꾼다. 카메라를 몸 밖으로 뺄 때는 detached로 표시해 시전자 자신의 모습이 그려지게 한다.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	private boolean detached;

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Shadow
	public abstract Vec3 position();

	@Shadow
	public abstract float yRot();

	@Shadow
	public abstract float xRot();

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void touhoumod$cutsceneCamera(float partialTick, CallbackInfo ci) {
		DriveClient.frame();
		double step = DriveClient.stepOffset(partialTick); // 턱과 계단을 부드럽게 타고 넘게
		if (step != 0.0) {
			setPosition(position().add(0.0, step, 0.0));
		}
		CutsceneDirector.CameraPose pose = CameraControl.cameraPose(partialTick, position(), yRot(), xRot());
		if (pose == null) {
			return;
		}
		if (pose.position() != null) {
			setPosition(pose.position());
			detached = true;
		}
		setRotation(pose.yaw(), pose.pitch());
		ViewWatch.rotated();
	}

	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void touhoumod$cutsceneFov(float partialTick, CallbackInfoReturnable<Float> cir) {
		cir.setReturnValue(CameraControl.fov(partialTick, cir.getReturnValueF()));
	}
}

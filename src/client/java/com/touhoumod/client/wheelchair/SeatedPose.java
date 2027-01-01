package com.touhoumod.client.wheelchair;

import com.touhoumod.character.roster.Lemuen;
import com.touhoumod.client.drive.DriveClient;
import com.touhoumod.client.drive.DriveViews;
import com.touhoumod.client.fx.StatusMarkersClient;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.network.DriveView;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;

/**
 * 르무엔의 앉은 자세. 휠체어 모델의 앉는 자리(엉덩이 높이 0.82, 뒤로 0.12블록)에 맞춰 몸을 옮기고 다리를 앞으로 편다.
 * 보이는 모습만 바꾸며 판정과 눈높이는 그대로다. 궁극기를 쓰는 동안에는 하늘을 겨눈다.
 */
public final class SeatedPose {
	/** 이 모습이 앉아 있는 르무엔이면 그 정보. */
	private record Seat(float tilt, boolean aimingUp) {
	}

	private static final RenderStateDataKey<Seat> SEAT = RenderStateDataKey.create(() -> "touhoumod seat");

	/** 서 있는 모델에서 몸을 뒤로 옮기는 거리 (모델 픽셀, 16 = 1블록. 모델은 15/16 크기로 그려진다). */
	private static final float BACK = 2.05f;
	/** 엉덩이를 앉는 높이까지 올린다 (모델 픽셀, -가 위). */
	private static final float HIP_RAISE = -2f;
	private static final float LEG_ANGLE = -82f;
	private static final float LEG_SPREAD = 5f;
	/** 주행 중 고개를 차체에서 돌릴 수 있는 최대 각도 (도). */
	private static final float MAX_HEAD_TURN = 85f;
	/** 하늘을 겨눌 때 팔 각도 (도). */
	private static final float AIM_UP = -165f;

	private SeatedPose() {
	}

	/** 그리기 직전: 르무엔이면 걷기, 웅크리기, 수영 모습을 없애고 앉은 자세로 표시한다. */
	public static void prepare(Avatar avatar, AvatarRenderState state, float partialTick) {
		if (!(avatar instanceof Player player) || !Lemuen.is(player) || state.isSpectator || avatar.isSleeping()) {
			state.setData(SEAT, null);
			return;
		}
		state.isPassenger = true; // 팔을 앞으로 내린 앉은 자세
		state.walkAnimationSpeed = 0f;
		state.isCrouching = false;
		state.swimAmount = 0f;
		state.isVisuallySwimming = false;
		DriveView view = DriveViews.get(avatar, partialTick);
		if (view != null) {
			float look = state.bodyRot + state.yRot;
			state.bodyRot = view.heading();
			state.yRot = Mth.clamp(Mth.wrapDegrees(look - view.heading()), -MAX_HEAD_TURN, MAX_HEAD_TURN);
		}
		if (avatar == Minecraft.getInstance().player) {
			state.y += DriveClient.stepOffset(partialTick);
		}
		boolean aimingUp = StatusMarkersClient.holders(ModEffects.MEMORIAL_WINGS).contains(avatar.getId());
		if (aimingUp) {
			state.xRot = -75f;
			state.yRot = 0f;
		}
		state.setData(SEAT, new Seat(view == null ? 0f : view.tilt(), aimingUp));
	}

	/** 차체가 기운 각도 (도). 앉아 있지 않으면 0. */
	public static float tilt(AvatarRenderState state) {
		Seat seat = state.getData(SEAT);
		return seat == null ? 0f : seat.tilt();
	}

	static boolean seated(AvatarRenderState state) {
		return state.getData(SEAT) != null;
	}

	/** 모델 자세를 정한 직후. */
	public static void apply(HumanoidModel<?> model, AvatarRenderState state) {
		Seat seat = state.getData(SEAT);
		if (seat == null) {
			return;
		}
		model.root().z += BACK;
		model.rightLeg.y += HIP_RAISE;
		model.leftLeg.y += HIP_RAISE;
		model.rightLeg.xRot = LEG_ANGLE * Mth.DEG_TO_RAD;
		model.leftLeg.xRot = LEG_ANGLE * Mth.DEG_TO_RAD;
		model.rightLeg.yRot = LEG_SPREAD * Mth.DEG_TO_RAD;
		model.leftLeg.yRot = -LEG_SPREAD * Mth.DEG_TO_RAD;
		model.rightLeg.zRot = 0f;
		model.leftLeg.zRot = 0f;
		if (seat.aimingUp()) {
			model.rightArm.xRot = AIM_UP * Mth.DEG_TO_RAD;
			model.rightArm.yRot = -0.1f;
			model.rightArm.zRot = 0f;
			model.leftArm.xRot = (AIM_UP + 8f) * Mth.DEG_TO_RAD;
			model.leftArm.yRot = 0.45f;
			model.leftArm.zRot = 0f;
		}
	}
}

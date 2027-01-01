package com.touhoumod.client.wheelchair;

import com.mojang.blaze3d.vertex.PoseStack;
import com.touhoumod.client.render.WheelchairRender;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

/** 인벤토리 화면의 작은 플레이어 모습에도 휠체어를 그린다. 월드에서는 {@link WheelchairRender}가 따로 그리므로 아무것도 하지 않는다. */
public final class WheelchairPreviewLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final RenderStateDataKey<Boolean> IN_SCREEN = RenderStateDataKey.create(() -> "touhoumod in screen");

	private WheelchairPreviewLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	public static void register() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) {
				helper.register(new WheelchairPreviewLayer(avatar));
			}
		});
	}

	/** 화면(인벤토리)에 그릴 모습이라고 표시한다. */
	public static void markInScreen(EntityRenderState state) {
		if (state instanceof AvatarRenderState) {
			state.setData(IN_SCREEN, true);
		}
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot,
			float xRot) {
		if (!Boolean.TRUE.equals(state.getData(IN_SCREEN)) || !SeatedPose.seated(state) || state.isInvisible) {
			return;
		}
		pose.pushPose();
		// 모델 좌표(위아래, 좌우가 뒤집히고 15/16 크기) → 발밑 바닥이 원점인 휠체어 좌표
		pose.translate(0f, 1.501f, 0f);
		pose.scale(-1f / 0.9375f, -1f / 0.9375f, 1f / 0.9375f);
		pose.mulPose(new org.joml.Matrix4f().rotateY((float) Math.PI));
		WheelchairRender.submitPreview(pose, collector, light);
		pose.popPose();
	}
}

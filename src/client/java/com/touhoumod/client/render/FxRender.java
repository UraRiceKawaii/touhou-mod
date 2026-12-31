package com.touhoumod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.touhoumod.TouhouMod;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.function.Consumer;

/**
 * 렌더링 이펙트가 마인크래프트 렌더링 API를 쓰는 유일한 곳.
 * <b>마인크래프트 버전이 바뀌어 렌더링 API가 달라지면 이 파일만 고치면 된다.</b>
 * 모양 코드는 {@link FxCanvas}, {@link FxFrame}, {@link FxLayer}만 쓴다.
 *
 * <p>26.3 기준 구현:
 * <ul>
 *   <li>그리는 시점: Fabric {@code LevelRenderEvents.COLLECT_SUBMITS} (월드를 그릴 때마다 한 번)</li>
 *   <li>그리기: {@code submitCustomGeometry}로 위치 + 색 사각형을 제출</li>
 *   <li>렌더 타입: 바닐라 디버그 사각형 파이프라인을 그대로 쓰고(셰이더 추가 없음), 정렬만 끈 타입을 만든다.
 *       정렬을 끄면 이펙트가 제출한 순서대로 그려지므로 반투명 빔의 층을 가까운 것부터 그릴 수 있다.
 *     <ul>
 *       <li>BACKDROP: 반투명 섞기 + 깊이 기록 + 양면 (직접 만든 파이프라인)</li>
 *       <li>SOLID: 반투명 섞기 + 깊이 검사만 + 양면 ({@code DEBUG_FILLED_BOX}, 26.3부터 깊이를 기록하지 않는다)</li>
 *       <li>GLOW: 반투명 섞기 + 깊이 검사만 (기록 안 함) + 양면 ({@code DEBUG_QUADS})</li>
 *     </ul>
 *   </li>
 *   <li>글자: 이름표처럼 카메라 방향으로 돌린 뒤 {@code submitText} (NORMAL: 벽, 블록에 가려진다)</li>
 *   <li>그림: 카메라 방향으로 돌린 사각형을 {@code entityTranslucentEmissive}(그림 파일, 반투명, 가장 밝게)로 제출</li>
 *   <li>화면 위치 변환({@link ScreenProjection})에 쓸 카메라 위치, 투영 행렬도 여기서 매 프레임 기억한다.</li>
 * </ul>
 */
public final class FxRender {
	private static final RenderType SOLID = RenderType.create("touhoumod_fx_solid",
			RenderSetup.builder(RenderPipelines.DEBUG_FILLED_BOX).createRenderSetup());
	private static final RenderType GLOW = RenderType.create("touhoumod_fx_glow",
			RenderSetup.builder(RenderPipelines.DEBUG_QUADS).createRenderSetup());
	/** SOLID와 같고 깊이를 기록한다. */
	private static final RenderType BACKDROP = RenderType.create("touhoumod_fx_backdrop",
			RenderSetup.builder(RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
					.withLocation(TouhouMod.id("pipeline/fx_backdrop"))
					.withDepthStencilState(DepthStencilState.DEFAULT).build()).createRenderSetup());
	/** 항상 가장 밝게 (블록, 하늘 빛 15). */
	private static final int FULL_BRIGHT = 0xF000F0;

	private static boolean captureRegistered;

	private FxRender() {
	}

	/** 월드를 그릴 때마다 renderer를 부른다. */
	public static void register(Consumer<FxFrame> renderer) {
		if (!captureRegistered) {
			captureRegistered = true;
			LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
				CameraRenderState camera = context.levelState().cameraRenderState;
				ScreenProjection.capture(camera.pos, camera.projectionMatrix, camera.viewRotationMatrix);
			});
		}
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> renderer.accept(new Frame(context,
				context.levelState().cameraRenderState.pos,
				Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false))));
	}

	private record Frame(LevelRenderContext context, Vec3 camera, float partialTick) implements FxFrame {
		@Override
		public void draw(FxLayer layer, Consumer<FxCanvas> painter) {
			RenderType type = switch (layer) {
				case BACKDROP -> BACKDROP;
				default -> SOLID;
				case GLOW -> GLOW;
			};
			// 게임은 같은 렌더 타입끼리 묶어 그리는데 묶음 사이의 순서는 정해져 있지 않다. FxLayer에 적힌 순서대로 그린다
			context.submitNodeCollector().order(layer.ordinal()).submitCustomGeometry(context.poseStack(), type,
					(pose, buffer) -> painter.accept((a, b, c, d, colorA, colorB, colorC, colorD) -> {
						vertex(pose, buffer, a, colorA);
						vertex(pose, buffer, b, colorB);
						vertex(pose, buffer, c, colorC);
						vertex(pose, buffer, d, colorD);
					}));
		}

		@Override
		public void billboardText(Vec3 center, String text, double height, int argb) {
			Font font = Minecraft.getInstance().font;
			FormattedCharSequence sequence = Component.literal(text).withStyle(ChatFormatting.BOLD).getVisualOrderText();
			float scale = (float) (height / font.lineHeight);
			PoseStack pose = context.poseStack();
			pose.pushPose();
			pose.translate(center.x, center.y, center.z);
			pose.mulPose(new Matrix4f().rotation(context.levelState().cameraRenderState.orientation));
			pose.scale(scale, -scale, scale);
			context.submitNodeCollector().submitText(pose, -font.width(sequence) / 2f, -font.lineHeight / 2f,
					sequence, false, Font.DisplayMode.NORMAL, FULL_BRIGHT, argb, 0, 0);
			pose.popPose();
		}

		@Override
		public void billboardSprite(Identifier texture, Vec3 center, double size, int argb) {
			float h = (float) (size / 2.0);
			PoseStack pose = context.poseStack();
			pose.pushPose();
			pose.translate(center.x, center.y, center.z);
			pose.mulPose(new Matrix4f().rotation(context.levelState().cameraRenderState.orientation));
			context.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(texture),
					(p, buffer) -> {
						// 앞뒤 모두 그린다 (어느 쪽이 카메라를 향해도 보이게). 그림 방향은 위치와 UV로 정해져 뒤집히지 않는다
						spriteVertex(p, buffer, -h, -h, 0f, 1f, argb);
						spriteVertex(p, buffer, h, -h, 1f, 1f, argb);
						spriteVertex(p, buffer, h, h, 1f, 0f, argb);
						spriteVertex(p, buffer, -h, h, 0f, 0f, argb);
						spriteVertex(p, buffer, -h, h, 0f, 0f, argb);
						spriteVertex(p, buffer, h, h, 1f, 0f, argb);
						spriteVertex(p, buffer, h, -h, 1f, 1f, argb);
						spriteVertex(p, buffer, -h, -h, 0f, 1f, argb);
					});
			pose.popPose();
		}

		private static void spriteVertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float u, float v,
				int argb) {
			buffer.addVertex(pose, x, y, 0f).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
					.setLight(FULL_BRIGHT).setNormal(pose, 0f, 0f, 1f);
		}

		private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, int argb) {
			buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(argb);
		}
	}
}

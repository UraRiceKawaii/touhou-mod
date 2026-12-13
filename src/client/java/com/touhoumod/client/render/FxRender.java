package com.touhoumod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.phys.Vec3;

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
 *       <li>SOLID: 반투명 섞기 + 깊이 기록 + 양면 ({@code DEBUG_FILLED_BOX})</li>
 *       <li>GLOW: 반투명 섞기 + 깊이 검사만 (기록 안 함) + 양면 ({@code DEBUG_QUADS})</li>
 *     </ul>
 *   </li>
 * </ul>
 */
public final class FxRender {
	private static final RenderType SOLID = RenderType.create("touhoumod_fx_solid",
			RenderSetup.builder(RenderPipelines.DEBUG_FILLED_BOX).createRenderSetup());
	private static final RenderType GLOW = RenderType.create("touhoumod_fx_glow",
			RenderSetup.builder(RenderPipelines.DEBUG_QUADS).createRenderSetup());

	private FxRender() {
	}

	/** 월드를 그릴 때마다 renderer를 부른다. */
	public static void register(Consumer<FxFrame> renderer) {
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> renderer.accept(new Frame(context,
				context.levelState().cameraRenderState.pos,
				Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false))));
	}

	private record Frame(LevelRenderContext context, Vec3 camera, float partialTick) implements FxFrame {
		@Override
		public void draw(FxLayer layer, Consumer<FxCanvas> painter) {
			RenderType type = layer == FxLayer.SOLID ? SOLID : GLOW;
			context.submitNodeCollector().submitCustomGeometry(context.poseStack(), type,
					(pose, buffer) -> painter.accept((a, b, c, d, colorA, colorB, colorC, colorD) -> {
						vertex(pose, buffer, a, colorA);
						vertex(pose, buffer, b, colorB);
						vertex(pose, buffer, c, colorC);
						vertex(pose, buffer, d, colorD);
					}));
		}

		private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, int argb) {
			buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(argb);
		}
	}
}

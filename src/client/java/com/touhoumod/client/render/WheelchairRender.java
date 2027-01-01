package com.touhoumod.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.touhoumod.TouhouMod;
import com.touhoumod.client.wheelchair.WheelchairModel;
import com.touhoumod.client.wheelchair.Wheelchairs;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * 휠체어 모델({@link WheelchairModel})을 그리는 곳. {@link FxRender}, {@link HudRender}와 함께 렌더링 API를 직접 쓰는 파일이다.
 *
 * <p>26.3 기준 구현: 부품마다 꼭짓점을 그래픽 카드 버퍼에 한 번만 올리고, 매 프레임에는 위치(행렬)만 바꿔 그린다.
 * 그래서 여러 명이 르무엔을 골라도 가볍다. 월드의 단단한 물체를 그리는 단계({@code LevelRenderer.executeSolid})에 끼어들어
 * 그리며({@code LevelRendererMixin}), 유니폼은 그 단계 전에 미리 써 둔다. 인벤토리의 작은 내 모습만은 그 단계가 없어서
 * 바닐라 제출 방식으로 그린다.
 */
public final class WheelchairRender {
	private static final RenderPipeline PIPELINE = RenderPipelines.register(
			RenderPipeline.builder(RenderPipelines.MATRICES_FOG_LIGHT_DIR_SNIPPET)
					.withLocation(TouhouMod.id("pipeline/wheelchair"))
					.withVertexShader(TouhouMod.id("core/wheelchair"))
					.withFragmentShader(TouhouMod.id("core/wheelchair"))
					.withBindGroupLayout(BindGroupLayouts.SAMPLER2)
					.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL)
					.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
					.withDepthStencilState(DepthStencilState.DEFAULT)
					.withColorTargetState(ColorTargetState.DEFAULT)
					.withCull(false)
					.build());
	/** 꼭짓점 하나의 크기: 위치 12 + 색 4 + 법선 4. */
	private static final int VERTEX_BYTES = 20;
	/** 인벤토리 그림에 쓰는 하얀 무늬 (바닐라 흰 콘크리트). */
	private static final Identifier WHITE = Identifier.withDefaultNamespace("textures/block/white_concrete.png");

	/** 부품 하나: 꼭짓점 버퍼. */
	private record Part(GpuBuffer buffer, int vertices) {
	}

	/** 이번 프레임에 그릴 부품과 그 위치. */
	private record Draw(Part part, GpuBufferSlice transform) {
	}

	private static Part body;
	private static List<Part> wheels;
	private static final List<Draw> DRAWS = new ArrayList<>();

	private WheelchairRender() {
	}

	public static void register() {
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> prepare(context.levelState().cameraRenderState));
	}

	/** 그리기 단계가 시작되기 전: 보이는 휠체어의 행렬을 써 둔다. */
	private static void prepare(CameraRenderState camera) {
		DRAWS.clear();
		float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		List<Wheelchairs.Instance> chairs = Wheelchairs.visible(camera.pos, partialTick, camera.cullFrustum::isVisible);
		WheelchairModel model = chairs.isEmpty() ? null : WheelchairModel.get();
		if (model == null) {
			return;
		}
		if (body == null) {
			body = upload(model.body());
			wheels = model.wheels().stream().map(wheel -> upload(wheel.mesh())).toList();
		}
		for (Wheelchairs.Instance chair : chairs) {
			add(camera, body, chair.base(), chair.light());
			for (int i = 0; i < wheels.size(); i++) {
				WheelchairModel.Wheel wheel = model.wheels().get(i);
				add(camera, wheels.get(i), wheel.transform(chair.base(), chair.distance() / wheel.radius()), chair.light());
			}
		}
	}

	private static void add(CameraRenderState camera, Part part, Matrix4f model, int light) {
		Matrix4f modelView = new Matrix4f(camera.viewRotationMatrix).mul(model);
		DRAWS.add(new Draw(part, RenderSystem.getDynamicUniforms().writeTransform(modelView,
				new Vector4f(1f, 1f, 1f, 1f), new Vector3f(light & 0xFFFF, light >>> 16, 0f), model)));
	}

	private static Part upload(WheelchairModel.Mesh mesh) {
		float[] v = mesh.vertices();
		ByteBuffer data = MemoryUtil.memAlloc(mesh.vertexCount() * VERTEX_BYTES);
		try {
			for (int i = 0; i < v.length; i += WheelchairModel.Mesh.STRIDE) {
				byte shade = (byte) Math.round(v[i + 6] * 255f);
				data.putFloat(v[i]).putFloat(v[i + 1]).putFloat(v[i + 2]);
				data.put(shade).put(shade).put(shade).put((byte) 255);
				data.put(normal(v[i + 3])).put(normal(v[i + 4])).put(normal(v[i + 5])).put((byte) 0);
			}
			data.flip();
			return new Part(RenderSystem.getDevice().createBuffer(() -> "touhoumod wheelchair", GpuBuffer.USAGE_VERTEX,
					data), mesh.vertexCount());
		} finally {
			MemoryUtil.memFree(data);
		}
	}

	private static byte normal(float n) {
		return (byte) Math.round(Math.clamp(n, -1f, 1f) * 127f);
	}

	/** 월드의 단단한 물체를 그리는 단계에서 부른다. */
	public static void draw(RenderPass pass) {
		if (DRAWS.isEmpty()) {
			return;
		}
		CompiledRenderPipeline pipeline = RenderSystem.getCompiledPipeline(PIPELINE);
		pass.setPipeline(pipeline);
		RenderSystem.bindDefaultUniforms(pass);
		pass.setUniform("Sampler2", Minecraft.getInstance().gameRenderer.levelLightmap(),
				RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		for (Draw draw : DRAWS) {
			pass.setUniform("DynamicTransforms", draw.transform());
			pass.setVertexBuffer(0, draw.part().buffer().slice());
			pass.draw(draw.part().vertices(), 1, 0, 0);
		}
		DRAWS.clear();
	}

	/** 인벤토리의 작은 내 모습 옆에 그린다. pose = 발밑 바닥이 원점, 위가 +y, 앞이 +z. */
	public static void submitPreview(PoseStack pose, SubmitNodeCollector collector, int light) {
		WheelchairModel model = WheelchairModel.get();
		if (model == null) {
			return;
		}
		Matrix4f none = new Matrix4f();
		submit(pose, collector, model.body(), none, light);
		for (WheelchairModel.Wheel wheel : model.wheels()) {
			submit(pose, collector, wheel.mesh(), wheel.transform(none, 0.0), light);
		}
	}

	private static void submit(PoseStack pose, SubmitNodeCollector collector, WheelchairModel.Mesh mesh, Matrix4f part,
			int light) {
		pose.pushPose();
		pose.mulPose(part);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (p, buffer) -> {
			float[] v = mesh.vertices();
			for (int i = 0; i < v.length; i += WheelchairModel.Mesh.STRIDE) {
				int corner = i / WheelchairModel.Mesh.STRIDE % 3;
				for (int repeat = 0; repeat < (corner == 2 ? 2 : 1); repeat++) { // 사각형만 받으므로 마지막 점을 두 번
					buffer.addVertex(p, v[i], v[i + 1], v[i + 2]).setColor(v[i + 6], v[i + 6], v[i + 6], 1f)
							.setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
							.setNormal(p, v[i + 3], v[i + 4], v[i + 5]);
				}
			}
		});
		pose.popPose();
	}
}

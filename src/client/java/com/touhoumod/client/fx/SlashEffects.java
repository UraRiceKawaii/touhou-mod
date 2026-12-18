package com.touhoumod.client.fx;

import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.network.SlashFxPayload;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.SlashVisual;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 짧게 번쩍이는 베기 자국 ({@link SlashVisual}, 코이시 기습). 서버가 {@link SlashFxPayload}로 알려 준다.
 * 베는 방향에 수직인 면에 비스듬한 초승달 빛이 빠르게 그어지고(앞 40%), 그대로 흐려지며 사라진다.
 * 시전자 화면에서는 {@link SlashVisual#casterAlpha()} 비율로 반투명.
 */
public final class SlashEffects {
	private static final int SEGMENTS = 18;
	/** 수명 중 초승달이 끝까지 그어지는 데 걸리는 비율. */
	private static final double DRAW_PART = 0.4;

	private record Slash(SlashVisual visual, int casterId, Vec3 center, Vec3 forward, double startTime) {
	}

	private static final List<Slash> SLASHES = new ArrayList<>();

	private SlashEffects() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(SlashFxPayload.TYPE, (payload, context) -> {
			ClientLevel level = Minecraft.getInstance().level;
			SlashVisual visual = FxVisual.get(payload.visual(), SlashVisual.class);
			if (level != null && visual != null) {
				SLASHES.add(new Slash(visual, payload.casterId(), payload.center(), payload.forward(),
						level.getGameTime()));
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(SLASHES::clear));
		FxRender.register(SlashEffects::render);
	}

	private static void render(FxFrame frame) {
		if (SLASHES.isEmpty()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null) {
			SLASHES.clear();
			return;
		}
		double now = level.getGameTime() + frame.partialTick();
		SLASHES.removeIf(s -> now - s.startTime() > s.visual().lifeTicks());
		for (Slash slash : SLASHES) {
			SlashVisual v = slash.visual();
			double life = (now - slash.startTime()) / Math.max(1, v.lifeTicks());
			double drawn = Math.min(1.0, life / DRAW_PART);
			double fade = life <= DRAW_PART ? 1.0 : 1.0 - (life - DRAW_PART) / (1.0 - DRAW_PART);
			boolean caster = mc.player != null && mc.player.getId() == slash.casterId() && !CameraControl.isDetached();
			float alpha = (float) (fade * (caster ? v.casterAlpha() : 1.0));
			if (alpha <= 0.01f) {
				continue;
			}
			// 면: forward에 수직. 비스듬하게 tilt만큼 기울인다
			Vec3 forward = slash.forward();
			Vec3 side = new Vec3(forward.z, 0.0, -forward.x).normalize();
			Vec3 up = new Vec3(0.0, 1.0, 0.0);
			double tilt = Math.toRadians(v.tiltDegrees());
			Vec3 a = side.scale(Math.cos(tilt)).add(up.scale(Math.sin(tilt)));
			Vec3 b = up.scale(Math.cos(tilt)).subtract(side.scale(Math.sin(tilt)));
			// 원의 중심은 자국 가운데보다 아래(b 반대쪽)에, 자국은 b 쪽으로 볼록
			Vec3 circle = slash.center().subtract(frame.camera()).subtract(b.scale(v.radius() * 0.6));
			double arc = Math.toRadians(v.arcDegrees());
			int edge = FxCanvas.argb(v.edgeColor(), 0.55f * alpha);
			int core = FxCanvas.argb(v.coreColor(), 0.95f * alpha);
			frame.draw(FxLayer.GLOW, canvas -> {
				crescent(canvas, circle, a, b, v.radius(), v.thickness() * 1.8, arc, drawn, edge);
				crescent(canvas, circle, a, b, v.radius(), v.thickness() * 0.6, arc, drawn, core);
			});
		}
	}

	/** 중심 circle, 반지름 radius의 원호를 따라 가운데가 두껍고 양끝이 뾰족한 초승달. drawn = 그어진 비율. */
	private static void crescent(FxCanvas canvas, Vec3 circle, Vec3 a, Vec3 b, double radius, double thickness,
			double arc, double drawn, int argb) {
		int count = Math.max(1, (int) Math.ceil(SEGMENTS * drawn));
		Vec3 prevIn = null;
		Vec3 prevOut = null;
		for (int i = 0; i <= count; i++) {
			double u = drawn * i / count; // 0 ~ drawn
			double angle = Math.PI * 0.5 + arc * (0.5 - u); // 한쪽 끝에서 반대쪽으로 그어진다
			Vec3 radial = a.scale(Math.cos(angle)).add(b.scale(Math.sin(angle)));
			double half = thickness * 0.5 * Math.sin(Math.PI * u);
			Vec3 in = circle.add(radial.scale(radius - half));
			Vec3 out = circle.add(radial.scale(radius + half));
			if (prevIn != null) {
				canvas.quad(prevIn, in, out, prevOut, argb);
			}
			prevIn = in;
			prevOut = out;
		}
	}
}

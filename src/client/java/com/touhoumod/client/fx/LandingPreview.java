package com.touhoumod.client.fx;

import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.network.LandingPreviewPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

/**
 * 충전 돌진(누관검 등)의 도착 미리보기. 충전 중인 시전자 화면에만 보인다.
 * 서버가 실제 돌진과 같은 계산으로 구한 도착 위치(발)를 매 틱 보내 주면, 그 높이에 범위 반경만큼
 * 반투명 원판 + 밝은 테두리 + 가운데 점을 그린다. 서버 소식이 끊기면 잠시 뒤 저절로 사라진다.
 */
public final class LandingPreview {
	/** 원판 색 (0xRRGGBB)과 불투명도 */
	private static final int FILL_RGB = 0x9FD8FF;
	private static final float FILL_ALPHA = 0.18f;
	/** 테두리 색과 불투명도, 두께 (블록) */
	private static final int EDGE_RGB = 0xE8F6FF;
	private static final float EDGE_ALPHA = 0.85f;
	private static final double EDGE_WIDTH = 0.08;
	/** 가운데(도착 지점) 표시 반경 */
	private static final double CENTER_RADIUS = 0.18;
	/** 바닥과 겹쳐 깜빡이지 않게 띄우는 높이 */
	private static final double LIFT = 0.03;
	private static final int SEGMENTS = 48;
	/** 이 틱 동안 새 소식이 없으면 숨긴다 */
	private static final int STALE_TICKS = 5;

	private static Vec3 landing;
	private static double radius;
	private static long receivedAt;

	private LandingPreview() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(LandingPreviewPayload.TYPE, (payload, context) -> {
			ClientLevel level = context.client().level;
			if (payload.visible() && level != null) {
				landing = payload.landing();
				radius = payload.radius();
				receivedAt = level.getGameTime();
			} else {
				landing = null;
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> landing = null));
		FxRender.register(LandingPreview::render);
	}

	private static void render(FxFrame frame) {
		ClientLevel level = Minecraft.getInstance().level;
		if (landing == null || level == null) {
			return;
		}
		if (level.getGameTime() - receivedAt > STALE_TICKS) {
			landing = null;
			return;
		}
		draw(frame, landing, radius);
	}

	/** 바닥 위치 at에 반경 radius의 표시를 그린다. */
	static void draw(FxFrame frame, Vec3 at, double radius) {
		Vec3 center = at.add(0.0, LIFT, 0.0).subtract(frame.camera());
		int fill = FxCanvas.argb(FILL_RGB, FILL_ALPHA);
		int edge = FxCanvas.argb(EDGE_RGB, EDGE_ALPHA);
		frame.draw(FxLayer.GLOW, canvas -> {
			disk(canvas, center, radius - EDGE_WIDTH, fill);
			band(canvas, center, radius - EDGE_WIDTH, radius, edge);
			disk(canvas, center, CENTER_RADIUS, edge);
		});
	}

	/** 수평 원판 (가운데에서 퍼지는 삼각형들). */
	private static void disk(FxCanvas canvas, Vec3 center, double r, int argb) {
		for (int i = 0; i < SEGMENTS; i++) {
			Vec3 a = point(center, r, i);
			Vec3 b = point(center, r, i + 1);
			canvas.quad(center, a, b, center, argb);
		}
	}

	/** 수평 고리 (안쪽 반경 inner ~ 바깥 반경 outer). */
	private static void band(FxCanvas canvas, Vec3 center, double inner, double outer, int argb) {
		for (int i = 0; i < SEGMENTS; i++) {
			canvas.quad(point(center, inner, i), point(center, outer, i), point(center, outer, i + 1),
					point(center, inner, i + 1), argb);
		}
	}

	private static Vec3 point(Vec3 center, double r, int i) {
		double a = Math.PI * 2.0 * i / SEGMENTS;
		return center.add(Math.cos(a) * r, 0.0, Math.sin(a) * r);
	}
}

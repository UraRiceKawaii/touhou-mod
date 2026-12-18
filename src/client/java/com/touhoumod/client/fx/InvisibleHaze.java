package com.touhoumod.client.fx;

import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.effect.ModEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 투명화한 상대가 가까이(내 몸에서 {@link #RANGE}블록 안) 있으면, 내 화면에만 아주 희미한 아지랑이 형체를 그린다.
 * 사람 모양 윤곽이 물결처럼 일렁이고, 가장자리로 갈수록 투명하다. 가까울수록 조금 더 진하다.
 */
public final class InvisibleHaze {
	// ===================== 모습 (여기서 바꾼다) =====================

	/** 아지랑이가 보이는 거리 (블록, 내 몸과 상대 몸 사이). */
	private static final double RANGE = 3.0;
	/** 가장 진할 때 불투명도 (아주 희미하게). */
	private static final float MAX_ALPHA = 0.16f;
	/** 아지랑이 색. */
	private static final int COLOR = 0xE6DEFF;
	/** 일렁이는 폭 (블록). */
	private static final double WAVE = 0.07;
	/** 높이 방향 마디 수. */
	private static final int SLICES = 16;

	private InvisibleHaze() {
	}

	public static void register() {
		FxRender.register(InvisibleHaze::render);
	}

	private static void render(FxFrame frame) {
		List<Integer> holders = StatusMarkersClient.holders(ModEffects.INVISIBLE);
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (holders.isEmpty() || level == null || mc.player == null) {
			return;
		}
		float pt = frame.partialTick();
		double time = level.getGameTime() + pt;
		for (int id : holders) {
			Entity entity = level.getEntity(id);
			if (entity == null || entity.isRemoved() || !InvisibleClient.hiddenFromMe(entity)) {
				continue; // 같은 팀은 반투명 몸이 보이므로 아지랑이 없음
			}
			double distance = Math.sqrt(entity.getBoundingBox().distanceToSqr(mc.player.getBoundingBox().getCenter()));
			if (distance > RANGE) {
				continue;
			}
			float alpha = MAX_ALPHA * (float) (0.4 + 0.6 * (1.0 - distance / RANGE));
			Vec3 feet = entity.getPosition(pt).subtract(frame.camera());
			Vec3 toCamera = new Vec3(-feet.x, 0.0, -feet.z);
			toCamera = toCamera.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : toCamera.normalize();
			Vec3 right = new Vec3(toCamera.z, 0.0, -toCamera.x);
			double height = entity.getBbHeight();
			double width = entity.getBbWidth();
			double phase = id * 1.7;
			frame.draw(FxLayer.GLOW, canvas -> silhouette(canvas, feet, right, height, width, time + phase, alpha));
		}
	}

	/** 아래에서 위로 마디를 쌓은 사람 모양. 마디마다 옆으로 일렁이고, 가운데 진하고 양옆으로 투명해진다. */
	private static void silhouette(FxCanvas canvas, Vec3 feet, Vec3 right, double height, double width, double time,
			float alpha) {
		int middle = FxCanvas.argb(COLOR, alpha);
		int edge = FxCanvas.argb(COLOR, 0.0f);
		Vec3 prevCenter = null;
		double prevHalf = 0.0;
		for (int i = 0; i <= SLICES; i++) {
			double t = (double) i / SLICES;
			double sway = Math.sin(time * 0.25 + t * 9.0) * WAVE + Math.sin(time * 0.13 + t * 4.0) * WAVE * 0.6;
			Vec3 center = feet.add(right.scale(sway)).add(0.0, t * height, 0.0);
			double half = width * 0.5 * profile(t);
			if (prevCenter != null) {
				Vec3 l0 = prevCenter.subtract(right.scale(prevHalf));
				Vec3 r0 = prevCenter.add(right.scale(prevHalf));
				Vec3 l1 = center.subtract(right.scale(half));
				Vec3 r1 = center.add(right.scale(half));
				canvas.quad(l0, prevCenter, center, l1, edge, middle, middle, edge);
				canvas.quad(prevCenter, r0, r1, center, middle, edge, edge, middle);
			}
			prevCenter = center;
			prevHalf = half;
		}
	}

	/** 높이 비율 t(0 = 발, 1 = 머리 꼭대기)에서 몸 너비 비율. 다리 → 몸통 → 목 → 머리. */
	private static double profile(double t) {
		if (t < 0.45) {
			return 0.8 + 0.4 * t;
		}
		if (t < 0.72) {
			return 1.0;
		}
		if (t < 0.78) {
			return 0.55;
		}
		double head = (t - 0.78) / 0.22; // 0 ~ 1
		return 0.75 * Math.sqrt(Math.max(0.0, 1.0 - Math.pow(head * 2.0 - 1.0, 4)));
	}
}

package com.touhoumod.client.fx;

import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.fx.shape.EyeShape;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.skill.GazeCurseSkill;
import com.touhoumod.skill.fx.GazeEyeVisual;
import com.touhoumod.util.Ticks;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 무의식의 시선({@link ModEffects#UNCONSCIOUS_GAZE}, 코이시 궁극기)에 걸린 엔티티 머리 위의 큰 검은 눈 ({@link GazeEyeVisual}).
 * 모두에게 보인다 (누가 걸렸는지는 {@code StatusMarkers}). 걸리면 천천히 떠지고, 효과가 끝나면 감기면서 사라진다.
 * 눈은 보는 사람 쪽을 향하되 아래로 숙여서 대상을 내려다보고, 눈동자도 아래(대상)를 본다.
 */
public final class GazeEyes {
	/** 엔티티 id → 눈이 나타나기 시작한 시간 (게임 시간, 틱). */
	private static final Map<Integer, Double> OPENED = new HashMap<>();
	/** 엔티티 id → 감기 시작한 시간과 그때 떠진 정도. */
	private static final Map<Integer, double[]> CLOSING = new HashMap<>();

	private GazeEyes() {
	}

	public static void register() {
		FxRender.register(GazeEyes::render);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			OPENED.clear();
			CLOSING.clear();
		}));
	}

	private static void render(FxFrame frame) {
		GazeEyeVisual v = GazeCurseSkill.eyeVisual();
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (v == null || level == null) {
			return;
		}
		double now = level.getGameTime() + frame.partialTick();
		double openTicks = Math.max(1.0, v.openSeconds() * Ticks.PER_SECOND);
		double closeTicks = Math.max(1.0, v.closeSeconds() * Ticks.PER_SECOND);

		List<Integer> holders = StatusMarkersClient.holders(ModEffects.UNCONSCIOUS_GAZE);
		Set<Integer> current = new HashSet<>(holders);
		for (int id : holders) {
			OPENED.putIfAbsent(id, now);
			CLOSING.remove(id);
		}
		// 효과가 끝난 대상: 지금 떠진 정도에서 감기 시작
		Iterator<Map.Entry<Integer, Double>> it = OPENED.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Integer, Double> entry = it.next();
			if (!current.contains(entry.getKey())) {
				CLOSING.put(entry.getKey(), new double[]{now, openness(now - entry.getValue(), openTicks)});
				it.remove();
			}
		}
		CLOSING.values().removeIf(c -> now - c[0] > closeTicks);

		for (Map.Entry<Integer, Double> entry : OPENED.entrySet()) {
			draw(frame, mc, level, v, entry.getKey(), openness(now - entry.getValue(), openTicks), 1.0f);
		}
		for (Map.Entry<Integer, double[]> entry : CLOSING.entrySet()) {
			double k = Mth.clamp((now - entry.getValue()[0]) / closeTicks, 0.0, 1.0);
			double open = entry.getValue()[1] * (1.0 - smooth(k));
			draw(frame, mc, level, v, entry.getKey(), open, (float) (1.0 - k * k));
		}
	}

	/** 천천히 떠지는 정도 (0~1, 부드럽게). */
	private static double openness(double age, double openTicks) {
		return smooth(Mth.clamp(age / openTicks, 0.0, 1.0));
	}

	private static double smooth(double t) {
		return t * t * (3.0 - 2.0 * t);
	}

	private static void draw(FxFrame frame, Minecraft mc, ClientLevel level, GazeEyeVisual v, int id, double open,
			float fade) {
		Entity entity = level.getEntity(id);
		if (entity == null || entity.isRemoved() || entity.isInvisibleTo(mc.player)) {
			return;
		}
		boolean self = entity == mc.player && mc.options.getCameraType().isFirstPerson() && !CameraControl.isDetached();
		float alpha = fade * (self ? v.casterAlpha() : 1.0f);
		if (alpha <= 0.01f) {
			return;
		}
		Vec3 center = entity.getPosition(frame.partialTick())
				.add(0.0, entity.getBbHeight() + v.aboveHead(), 0.0).subtract(frame.camera());
		// 보는 사람 쪽(수평)을 향하되 아래로 숙인다
		Vec3 toCamera = new Vec3(-center.x, 0.0, -center.z);
		toCamera = toCamera.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : toCamera.normalize();
		double down = Math.toRadians(v.lookDownDegrees());
		Vec3 front = toCamera.scale(Math.cos(down)).add(0.0, -Math.sin(down), 0.0);
		Vec3 right = new Vec3(toCamera.z, 0.0, -toCamera.x);
		Vec3 up = right.cross(front).normalize();
		if (up.y < 0.0) {
			right = right.scale(-1.0);
			up = up.scale(-1.0);
		}
		EyeShape.Frame f = new EyeShape.Frame(center, right, up, front);
		double halfW = v.width() * 0.5;
		double halfH = v.height() * 0.5;
		double innerW = halfW * 0.9;
		double innerH = halfH * 0.8;
		double pupilY = -innerH * 0.25 * open; // 아래(대상)를 본다
		double rimMin = halfH * 0.08; // 감겨도 남는 테두리 선 두께

		frame.draw(FxLayer.GLOW, canvas -> EyeShape.glow(canvas, f, -0.01, halfW * 1.4,
				FxCanvas.argb(v.glowColor(), 0.35f * alpha * (float) Math.max(0.2, open)),
				FxCanvas.argb(v.glowColor(), 0.0f)));
		frame.draw(FxLayer.SOLID, canvas -> {
			EyeShape.almond(canvas, f, 0.0, halfW, halfH, open, rimMin, FxCanvas.argb(v.rimColor(), alpha));
			EyeShape.almond(canvas, f, 0.01, innerW, innerH, open, 0.0, FxCanvas.argb(v.eyeColor(), alpha));
			EyeShape.clippedDisk(canvas, f, 0.02, 0.0, pupilY, innerH * 0.85, innerW, innerH, open,
					FxCanvas.argb(v.irisColor(), alpha));
			EyeShape.clippedDisk(canvas, f, 0.03, 0.0, pupilY, innerH * 0.45, innerW, innerH, open,
					FxCanvas.argb(v.pupilColor(), alpha));
			// 눈동자 위의 작은 빛 (살아 있는 눈처럼)
			EyeShape.clippedDisk(canvas, f, 0.04, innerH * 0.25, pupilY + innerH * 0.25, innerH * 0.1, innerW,
					innerH, open, FxCanvas.argb(v.rimColor(), alpha * 0.9f));
		});
	}
}

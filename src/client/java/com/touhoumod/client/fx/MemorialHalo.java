package com.touhoumod.client.fx;

import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.fx.shape.SigilShape;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.effect.ModEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * 르무엔 궁극기 동안 머리에 뜨는 분홍 헤일로: 하얀 심이 든 고리와 둘레로 뻗은 수정 조각들. 하늘을 겨누느라 젖힌 머리를 따라
 * 비스듬히 뜬다. 날개({@link FrenzyWings})처럼 {@link ModEffects#MEMORIAL_WINGS}가 걸린 동안 보이고, 끝나면 조각이 흩어지며 사라진다.
 */
public final class MemorialHalo {
	private static final int PINK = 0xFF5FB0;
	private static final int LIGHT_PINK = 0xFFB0DC;
	private static final int WHITE = 0xFFFFFF;
	private static final double OPEN_TICKS = 5.0;
	private static final double CLOSE_TICKS = 9.0;
	/** 목 높이 (블록), 목에서 헤일로까지 거리, 뒤로 기운 각도 (도), 앉은 몸이 뒤로 물러난 거리. */
	private static final double NECK = 1.41;
	private static final double DISTANCE = 0.74;
	private static final double LEAN = 48.0;
	private static final double SEAT_BACK = 0.12;
	private static final double RADIUS = 0.36;
	private static final int SPIKES = 12;
	/** 이보다 멀리(블록²) 옮겨졌으면 부활 이동이라 따라가지 않는다. */
	private static final double TELEPORT_SQR = 16.0;

	/** 머리 위 헤일로 하나. */
	private static final class Halo {
		final double start;
		double end = Double.NaN;
		Vec3 feet;
		double yaw;

		Halo(double start) {
			this.start = start;
		}
	}

	private static final Map<Integer, Halo> HALOS = new HashMap<>();

	private MemorialHalo() {
	}

	public static void register() {
		FxRender.register(MemorialHalo::render);
	}

	private static void render(FxFrame frame) {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null || mc.player == null) {
			HALOS.clear();
			return;
		}
		Set<Integer> holders = new HashSet<>(StatusMarkersClient.holders(ModEffects.MEMORIAL_WINGS));
		if (holders.isEmpty() && HALOS.isEmpty()) {
			return;
		}
		double time = level.getGameTime() + frame.partialTick();
		for (int id : holders) {
			Halo halo = HALOS.get(id);
			if (halo == null || !Double.isNaN(halo.end)) {
				HALOS.put(id, new Halo(time));
			}
		}
		for (Iterator<Map.Entry<Integer, Halo>> it = HALOS.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<Integer, Halo> entry = it.next();
			Halo halo = entry.getValue();
			LivingEntity owner = level.getEntity(entry.getKey()) instanceof LivingEntity living ? living : null;
			if (holders.contains(entry.getKey())) {
				if (owner != null) {
					Vec3 now = owner.getPosition(frame.partialTick());
					if (halo.feet == null || now.distanceToSqr(halo.feet) < TELEPORT_SQR) {
						halo.feet = now;
						halo.yaw = Mth.rotLerp(frame.partialTick(), owner.yBodyRotO, owner.yBodyRot);
					}
				}
			} else if (Double.isNaN(halo.end)) {
				halo.end = time;
			}
			double closing = Double.isNaN(halo.end) ? 0.0 : (time - halo.end) / CLOSE_TICKS;
			if (closing >= 1.0) {
				it.remove();
				continue;
			}
			boolean ownView = owner == mc.player && mc.options.getCameraType().isFirstPerson()
					&& !CameraControl.isDetached();
			if (halo.feet == null || owner == null || ownView || owner.isInvisibleTo(mc.player)) {
				continue;
			}
			double open = Math.min(1.0, (time - halo.start) / OPEN_TICKS);
			frame.draw(FxLayer.GLOW, canvas -> draw(canvas, frame.camera(), halo, open, closing, time));
		}
	}

	private static void draw(FxCanvas canvas, Vec3 camera, Halo halo, double open, double closing, double time) {
		double yaw = Math.toRadians(halo.yaw);
		Vec3 forward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
		Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
		double lean = Math.toRadians(LEAN);
		Vec3 up = new Vec3(0.0, Math.cos(lean), 0.0).add(forward.scale(-Math.sin(lean)));
		Vec3 front = right.cross(up);
		double grow = 1.0 - Math.pow(1.0 - open, 3.0);
		double out = 1.0 - (1.0 - closing) * (1.0 - closing);
		float alpha = (float) (Math.min(1.0, open * 2.0) * (1.0 - closing));
		Vec3 center = halo.feet.subtract(camera).add(0.0, NECK, 0.0).subtract(forward.scale(SEAT_BACK))
				.add(up.scale(DISTANCE + 0.02 * Math.sin(time * 0.2) + 0.12 * out));
		double radius = RADIUS * (0.3 + 0.7 * grow) * (1.0 + 0.5 * out);
		double turn = time * 0.05 + (1.0 - grow) * 2.5;

		SigilShape.ring(canvas, center, right, front, radius, 0.34, PINK, alpha * 0.45f);
		SigilShape.ring(canvas, center, right, front, radius, 0.12, PINK, alpha);
		SigilShape.ring(canvas, center, right, front, radius, 0.05, WHITE, alpha);
		SigilShape.ring(canvas, center, right, front, radius * 0.72, 0.03, LIGHT_PINK, alpha * 0.8f);
		for (int i = 0; i < SPIKES; i++) {
			boolean big = i % 3 == 0;
			Vec3 along = SigilShape.direction(right, front, turn + Math.PI * 2.0 * i / SPIKES);
			Vec3 side = along.cross(up);
			double length = (big ? 0.34 : 0.15) * grow;
			Vec3 from = center.add(along.scale(radius + 0.05 + 0.5 * out));
			SigilShape.crystal(canvas, from, along, side, length, big ? 0.08 : 0.05, WHITE, PINK, alpha);
		}
		for (int i = 0; i < 5; i++) { // 둘레를 도는 작은 빛
			Vec3 along = SigilShape.direction(right, front, -time * 0.13 + Math.PI * 2.0 * i / 5.0);
			Vec3 at = center.add(along.scale(radius * 1.55)).add(up.scale(0.05 * Math.sin(time * 0.3 + i * 2.0)));
			SigilShape.floatingCrystal(canvas, at, up, 0.11, 0.04, WHITE, LIGHT_PINK, alpha * 0.9f);
		}
	}
}

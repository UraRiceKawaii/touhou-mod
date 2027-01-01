package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.skill.fx.FxShapes;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * 총에서 나가는 에너지 탄 ({@link com.touhoumod.client.render.FxLayer#GLOW}로 그릴 것): 앞에 충격파를 두른 에너지 덩어리,
 * 지나간 자리에 남는 빛줄기와 퍼지는 고리, 부딪힌 자리에서 터지는 모습. 좌표는 모두 카메라 기준.
 */
public final class EnergyPelletShape {
	private static final int RING_SEGMENTS = 28;
	private static final int WINGS = 6;
	/** 지나간 자리에 고리가 생기는 간격 (블록). */
	private static final double RING_EVERY = 0.85;

	private EnergyPelletShape() {
	}

	/** 색 (0xRRGGBB): core 가운데, mid 몸체, accent 감는 빛줄기와 불티. */
	public record Colors(int core, int mid, int accent) {
	}

	/** 날아가는 에너지 덩어리와, 머리에서 뒤로 젖혀지는 충격파. tail = 꼬리 길이. */
	public static void bolt(FxCanvas canvas, Vec3 head, Vec3 direction, double tail, double size, Colors colors,
			double seconds, float alpha) {
		EnergyBoltShape.draw(canvas, head, direction, tail, size, colors.core(), colors.mid(), colors.accent(), seconds, alpha);
		Vec3[] basis = FxShapes.perpendicularBasis(direction);
		Vec3 nose = head.add(direction.scale(size * 1.9));
		for (int i = 0; i < WINGS; i++) {
			double angle = Math.PI * 2.0 * i / WINGS + seconds * 9.0;
			Vec3 out = basis[0].scale(Math.cos(angle)).add(basis[1].scale(Math.sin(angle)));
			Vec3 bend = nose.subtract(direction.scale(size * 1.5)).add(out.scale(size * 1.35));
			Vec3 end = nose.subtract(direction.scale(size * 5.0)).add(out.scale(size * 2.3));
			EnergyBoltShape.streak(canvas, nose, bend, size * 0.05, FxCanvas.argb(colors.accent(), alpha * 0.7f));
			EnergyBoltShape.streak(canvas, bend, end, size * 0.04, FxCanvas.argb(colors.accent(), alpha * 0.4f));
		}
	}

	/**
	 * 지나간 자리: 가늘어지며 사라지는 빛줄기와, 탄이 지난 순간부터 퍼지는 고리들.
	 *
	 * @param length   지금까지 날아간 거리 (블록)
	 * @param traveled 멈추지 않았다면 날아갔을 거리 (지난 시간을 재는 데 쓴다)
	 * @param linger   지난 뒤 남아 있는 시간을 거리로 나타낸 것 (속도 × 시간)
	 */
	public static void wake(FxCanvas canvas, Vec3 start, Vec3 direction, double length, double traveled, double linger,
			double size, Colors colors, float alpha) {
		int steps = Math.max(1, (int) Math.ceil(length / 0.3));
		for (int i = 0; i < steps; i++) {
			double at = length * (i + 0.5) / steps;
			double left = 1.0 - (traveled - at) / linger;
			if (left <= 0.0) {
				continue;
			}
			Vec3 from = start.add(direction.scale(length * i / steps));
			Vec3 to = start.add(direction.scale(length * (i + 1) / steps));
			EnergyBoltShape.streak(canvas, from, to, size * 0.9 * left, FxCanvas.argb(colors.mid(), alpha * 0.4f * (float) left));
			EnergyBoltShape.streak(canvas, from, to, size * 0.3 * left, FxCanvas.argb(colors.core(), alpha * 0.8f * (float) left));
		}
		Vec3[] basis = FxShapes.perpendicularBasis(direction);
		for (double at = RING_EVERY * 0.6; at < length; at += RING_EVERY) {
			double k = (traveled - at) / linger;
			if (k > 0.0 && k < 1.0) {
				ring(canvas, start.add(direction.scale(at)), basis, size * (1.2 + 2.2 * easeOut(k)), size * 0.55, colors.mid(),
						alpha * 0.75f * (float) (1.0 - k));
			}
		}
	}

	/** 부딪힌 자리에서 터지는 모습: 섬광, 퍼지는 고리 둘, 온 쪽으로 튀는 불티. k = 진행 (0~1). */
	public static void burst(FxCanvas canvas, Vec3 at, Vec3 direction, double k, double size, Colors colors, long seed,
			float alpha) {
		float fade = alpha * (float) (1.0 - k);
		double out = easeOut(k);
		GlowOrbShape.draw(canvas, at, size * 1.3 * (1.0 - k), size * (2.4 + 0.8 * out), colors.mid(), colors.mid(), fade * 0.7f);
		GlowOrbShape.draw(canvas, at, size * 0.9 * (1.0 - k), size * 1.8 * (1.0 - 0.5 * k), colors.core(), colors.core(), fade);
		Vec3[] basis = FxShapes.perpendicularBasis(direction);
		ring(canvas, at, basis, size * (0.8 + 2.4 * out), size * 0.7, colors.mid(), fade);
		ring(canvas, at, basis, size * (0.5 + 1.5 * out), size * 0.3, colors.core(), fade);
		Random random = new Random(seed);
		for (int i = 0; i < 12; i++) {
			double angle = Math.PI * 2.0 * (i + random.nextDouble()) / 12.0;
			double back = 0.1 + 0.8 * random.nextDouble();
			double reach = size * (3.0 + 3.0 * random.nextDouble());
			Vec3 way = basis[0].scale(Math.cos(angle)).add(basis[1].scale(Math.sin(angle))).subtract(direction.scale(back))
					.normalize();
			EnergyBoltShape.streak(canvas, at.add(way.scale(reach * out * 0.55)), at.add(way.scale(reach * out)),
					size * 0.13 * (1.0 - k), FxCanvas.argb(i % 3 == 0 ? colors.core() : colors.accent(), fade));
		}
	}

	/** 날아가는 방향에 수직으로 선 고리. 띠 가운데가 밝고 가장자리는 투명하다. */
	private static void ring(FxCanvas canvas, Vec3 center, Vec3[] basis, double radius, double width, int color,
			float alpha) {
		int mid = FxCanvas.argb(color, alpha);
		int clear = FxCanvas.argb(color, 0f);
		double in = Math.max(0.0, radius - width / 2.0);
		double far = radius + width / 2.0;
		Vec3 previous = basis[0];
		for (int i = 1; i <= RING_SEGMENTS; i++) {
			double angle = Math.PI * 2.0 * i / RING_SEGMENTS;
			Vec3 next = basis[0].scale(Math.cos(angle)).add(basis[1].scale(Math.sin(angle)));
			Vec3 a = center.add(previous.scale(radius));
			Vec3 b = center.add(next.scale(radius));
			canvas.quad(center.add(previous.scale(in)), a, b, center.add(next.scale(in)), clear, mid, mid, clear);
			canvas.quad(a, center.add(previous.scale(far)), center.add(next.scale(far)), b, mid, clear, clear, mid);
			previous = next;
		}
	}

	private static double easeOut(double k) {
		return 1.0 - (1.0 - k) * (1.0 - k);
	}
}

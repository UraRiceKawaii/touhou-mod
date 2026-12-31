package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 황사 속: 먼 곳을 모두 가리는 모래빛 벽, 가까워질수록 옅어지는 안개, 바람에 휘날리는 모래. */
public final class DustStormShape {
	private static final int AROUND = 40;
	private static final int UPWARD = 20;
	private static final int LIGHT = 0xE2C07C;
	private static final int DARK = 0xB88A45;
	private static final int GRAIN = 0xF3DDA8;
	private static final int GRAIN_DARK = 0x8F6A34;
	private static final int GRAINS = 260;
	/** 모래알이 도는 정육면체 한 변 (블록)과 바람 (블록/초). */
	private static final double BOX = 9.0;
	private static final Vec3 WIND = new Vec3(13.0, -0.8, 4.5);

	private DustStormShape() {
	}

	/** center를 둘러싼 구 한 겹. 구름처럼 얼룩진 모래색이 바람을 따라 흐른다. */
	public static void shell(FxCanvas canvas, Vec3 center, double radius, double seconds, float alpha) {
		for (int j = 0; j < UPWARD; j++) {
			double e0 = Math.PI * j / UPWARD - Math.PI / 2.0;
			double e1 = Math.PI * (j + 1) / UPWARD - Math.PI / 2.0;
			for (int i = 0; i < AROUND; i++) {
				double a0 = Math.PI * 2.0 * i / AROUND;
				double a1 = Math.PI * 2.0 * ((i + 1) % AROUND) / AROUND;
				canvas.quad(at(center, radius, a0, e0), at(center, radius, a1, e0), at(center, radius, a1, e1),
						at(center, radius, a0, e1), color(a0, e0, seconds, alpha), color(a1, e0, seconds, alpha),
						color(a1, e1, seconds, alpha), color(a0, e1, seconds, alpha));
			}
		}
	}

	private static Vec3 at(Vec3 center, double radius, double angle, double elevation) {
		double flat = Math.cos(elevation) * radius;
		return center.add(Math.cos(angle) * flat, Math.sin(elevation) * radius, Math.sin(angle) * flat);
	}

	private static int color(double angle, double elevation, double seconds, float alpha) {
		double n = Math.sin(angle * 3.0 - seconds * 5.0 + elevation * 4.0) + Math.sin(angle * 5.0 + seconds * 7.0 - elevation * 7.0)
				+ Math.sin(elevation * 9.0 + seconds * 3.0);
		return FxCanvas.argb(ARGB.linearLerp((float) Mth.clamp(0.5 + n / 5.0, 0.0, 1.0), DARK, LIGHT), alpha);
	}

	/** 휘날리는 모래. eye 둘레를 바람 방향으로 끊임없이 지나간다. 자리는 월드에 고정되어 움직이면 스쳐 지나간다. */
	public static void grains(FxCanvas canvas, Vec3 eye, Vec3 camera, double seconds, float alpha) {
		Vec3 way = WIND.normalize();
		for (int i = 0; i < GRAINS; i++) {
			double speed = 0.7 + 0.6 * random(i + 900);
			Vec3 offset = new Vec3(wrap(random(i) * BOX + WIND.x * speed * seconds - eye.x),
					wrap(random(i + 300) * BOX + WIND.y * speed * seconds - eye.y),
					wrap(random(i + 600) * BOX + WIND.z * speed * seconds - eye.z));
			double distance = offset.length();
			if (distance < 0.5 || distance > BOX / 2.0) {
				continue;
			}
			float fade = (float) Math.min(1.0, (BOX / 2.0 - distance) / 1.0) * alpha;
			Vec3 at = eye.add(offset).subtract(camera);
			EnergyBoltShape.streak(canvas, at.subtract(way.scale(0.15 + 0.3 * random(i + 50))), at,
					0.006 + 0.012 * random(i + 70), FxCanvas.argb(i % 3 == 0 ? GRAIN_DARK : GRAIN, fade * 0.9f));
		}
	}

	private static double wrap(double value) {
		return value - Math.floor(value / BOX) * BOX - BOX / 2.0;
	}

	private static double random(int index) {
		double v = Math.sin(index * 78.233 + 4.1) * 43758.5453;
		return v - Math.floor(v);
	}
}

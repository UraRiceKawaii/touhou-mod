package com.touhoumod.client.fx;

import com.touhoumod.skill.Floors;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 바닥에 그리는 큰 문양을 계단과 턱에 맞춰 얹기 위한 높이 지도. 중심과 높이가 비슷한({@link #REACH}) 바닥만 따라가고,
 * 벽이나 낭떠러지에서는 중심과 같은 높이로 둔다. 문양이 턱에 묻히지 않게 둘레에서 가장 높은 값을 쓴다.
 */
final class GroundDrape {
	private static final double CELL = 0.5;
	/** 중심에서 한쪽으로 칸 수. */
	private static final int HALF = 15;
	private static final int SIZE = HALF * 2 + 1;
	/** 따라가는 높이 차이 (블록). */
	private static final double REACH = 1.25;
	/** 움직이지 않아도 다시 살피는 간격 (틱). */
	private static final long REFRESH_TICKS = 10;

	private final double[] raw = new double[SIZE * SIZE];
	private final double[] high = new double[SIZE * SIZE];
	private Vec3 center;
	private long sampledAt;
	private int originX;
	private int originZ;

	/** center(표시의 실제 위치) 둘레의 바닥을 살핀다. 그대로면 다시 계산하지 않는다. */
	void update(Level level, Vec3 at) {
		long now = level.getGameTime();
		if (at.equals(center) && now - sampledAt < REFRESH_TICKS) {
			return;
		}
		center = at;
		sampledAt = now;
		originX = Mth.floor(at.x / CELL) - HALF;
		originZ = Mth.floor(at.z / CELL) - HALF;
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		for (int i = 0; i < SIZE; i++) {
			for (int j = 0; j < SIZE; j++) {
				raw[i * SIZE + j] = offset(level, cursor, (originX + i + 0.5) * CELL, (originZ + j + 0.5) * CELL);
			}
		}
		for (int i = 0; i < SIZE; i++) {
			for (int j = 0; j < SIZE; j++) {
				double best = Double.NEGATIVE_INFINITY;
				for (int a = Math.max(0, i - 1); a <= Math.min(SIZE - 1, i + 1); a++) {
					for (int b = Math.max(0, j - 1); b <= Math.min(SIZE - 1, j + 1); b++) {
						best = Math.max(best, raw[a * SIZE + b]);
					}
				}
				high[i * SIZE + j] = best;
			}
		}
	}

	private double offset(Level level, BlockPos.MutableBlockPos cursor, double x, double z) {
		for (int y = Mth.floor(center.y + REACH); y >= Mth.floor(center.y - REACH) - 1; y--) {
			double top = Floors.top(level, cursor.set(Mth.floor(x), y, Mth.floor(z)), x, z);
			if (!Double.isNaN(top)) {
				return Math.abs(top - center.y) <= REACH ? top - center.y : 0.0;
			}
		}
		return 0.0;
	}

	/** 월드 좌표 (x, z)에서 중심과의 높이 차이. */
	double at(double x, double z) {
		double u = Math.clamp(x / CELL - 0.5 - originX, 0.0, SIZE - 1.001);
		double v = Math.clamp(z / CELL - 0.5 - originZ, 0.0, SIZE - 1.001);
		int i = (int) u;
		int j = (int) v;
		double a = Mth.lerp(v - j, high[i * SIZE + j], high[i * SIZE + j + 1]);
		double b = Mth.lerp(v - j, high[(i + 1) * SIZE + j], high[(i + 1) * SIZE + j + 1]);
		return Mth.lerp(u - i, a, b);
	}
}

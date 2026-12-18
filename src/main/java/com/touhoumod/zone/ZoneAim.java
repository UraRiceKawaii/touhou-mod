package com.touhoumod.zone;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.function.Function;

/**
 * 바라보는 방향에 가장 가까운 거점 고르기 (모미지 "천리안"). 서버(순간이동)와 클라이언트(화면 강조)가 같은 계산을 쓴다.
 *
 * <p>시선 방향과 "눈 → 거점 아이콘 위치" 방향 사이의 각도가 가장 작은 거점을 고른다. 각도가 {@link #MAX_ANGLE_DEGREES}를
 * 넘으면 고르지 않는다. 벽이나 블록에 가려져 있어도 고르고, 거리 제한은 없다 (같은 차원의 거점만 넘겨준다).
 */
public final class ZoneAim {
	/** 시선에서 이 각도(도) 안에 있는 거점만 고른다. */
	public static final double MAX_ANGLE_DEGREES = 30.0;
	private static final double MIN_COS = Math.cos(Math.toRadians(MAX_ANGLE_DEGREES));

	private ZoneAim() {
	}

	/** 화면의 거점 아이콘이 가리키는 위치 (기둥 위 게이지 높이). 고를 때도 이 점을 본다. */
	public static Vec3 markerPoint(BlockPos center) {
		return new Vec3(center.getX() + 0.5,
				center.getY() + 1.0 + ZoneConfig.PILLAR_HEIGHT + ZoneConfig.GAUGE_ABOVE_PILLAR,
				center.getZ() + 0.5);
	}

	/**
	 * zones 가운데 시선 방향에 가장 가까운 거점. 각도 안에 없으면 null.
	 *
	 * @param eye    눈 위치
	 * @param look   시선 방향 (단위 벡터)
	 * @param center 거점 → 거점 바닥 가운데 블록
	 */
	public static <T> T pick(Vec3 eye, Vec3 look, Collection<T> zones, Function<T, BlockPos> center) {
		T best = null;
		double bestCos = MIN_COS;
		for (T zone : zones) {
			Vec3 to = markerPoint(center.apply(zone)).subtract(eye);
			double length = to.length();
			if (length < 1.0e-6) {
				continue;
			}
			double cos = to.dot(look) / length;
			if (cos >= bestCos) {
				best = zone;
				bestCos = cos;
			}
		}
		return best;
	}
}

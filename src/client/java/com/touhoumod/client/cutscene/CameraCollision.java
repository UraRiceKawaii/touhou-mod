package com.touhoumod.client.cutscene;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 카메라가 블록 안으로 들어가지 않게 하기 (궁극기 연출, 점령 시점이 같이 쓴다).
 * 기준점(시전자 눈)에서 원하는 카메라 위치까지 블록에 막히면 카메라를 기준점 쪽으로 당긴다.
 * 바닐라 3인칭 카메라와 같은 방식: 작은 상자의 8 모서리에서 각각 광선을 쏴 가장 가까운 막힘까지.
 * 가까워질 때는 바로 당기고 (블록 안이 보이지 않게), 막힘이 풀릴 때는 부드럽게 원래 거리로 돌아간다.
 */
final class CameraCollision {
	/** 카메라와 블록 사이 여유 (블록). 바닐라 3인칭과 같은 값. */
	private static final double MARGIN = 0.1;
	/** 막힘이 풀릴 때 원래 거리로 돌아가는 빠르기 (틱당 비율). */
	private static final double RECOVER_RATE = 0.3;

	/** 막혀서 줄어든 거리 비율 (0~1). */
	private double reach = 1.0;
	private double lastTime = Double.NaN;

	void reset() {
		reach = 1.0;
		lastTime = Double.NaN;
	}

	/**
	 * @param time 지금 시간 (틱, 보간 포함). 거리 회복 속도 계산용
	 * @return 블록에 막히지 않는 카메라 위치
	 */
	Vec3 resolve(ClientLevel level, Entity viewer, Vec3 pivot, Vec3 desired, double time) {
		Vec3 delta = desired.subtract(pivot);
		double distance = delta.length();
		double target = 1.0;
		if (distance > 1.0E-3) {
			double nearest = distance;
			for (int corner = 0; corner < 8; corner++) {
				Vec3 offset = new Vec3(
						((corner & 1) * 2 - 1) * MARGIN,
						((corner >> 1 & 1) * 2 - 1) * MARGIN,
						((corner >> 2 & 1) * 2 - 1) * MARGIN);
				Vec3 from = pivot.add(offset);
				BlockHitResult hit = level.clip(new ClipContext(from, desired.add(offset),
						ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, viewer));
				if (hit.getType() != HitResult.Type.MISS) {
					nearest = Math.min(nearest, hit.getLocation().distanceTo(from));
				}
			}
			target = nearest / distance;
		}

		double dt = Double.isNaN(lastTime) ? 0.0 : Math.max(0.0, time - lastTime);
		lastTime = time;
		if (target < reach) {
			reach = target;
		} else {
			reach += (target - reach) * (1.0 - Math.exp(-RECOVER_RATE * dt));
		}
		return pivot.add(delta.scale(reach));
	}
}

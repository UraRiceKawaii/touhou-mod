package com.touhoumod.skill.shield;

import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 방패가 큰 공격(레이저, 검기)에서 잘라 내는 부분 하나. 공격은 한 방향으로 나란히 나아가므로, 단면의 점마다
 * 지나온 길이 방패 앞면을 뚫었는지만 보면 가려진 부분과 방패 밖 부분이 정확히 나뉜다.
 *
 * @param shieldId 막은 방패의 이펙트 번호 (클라이언트가 빔을 그리는 동안 움직이는 방패를 따라가게 할 때 쓴다)
 * @param plane 막는 순간의 방패
 * @param since 방패가 막기 시작했을 때 공격이 이미 나아간 거리 (블록). 그 전에 지나간 부분은 자르지 않는다. 레이저는 0
 */
public record ShieldCut(int shieldId, ShieldPlane plane, double since) {
	/** 좌표를 옮긴 것 (클라이언트가 카메라 기준 좌표로 그릴 때). */
	public ShieldCut moved(Vec3 offset) {
		return at(plane.bottom().add(offset));
	}

	/** 방패 위치만 바꾼 것. */
	public ShieldCut at(Vec3 bottom) {
		return new ShieldCut(shieldId, plane.at(bottom), since);
	}

	/**
	 * 지금 point에 있는 공격의 한 점이 방패에 가려져 사라졌는지.
	 *
	 * @param direction 공격이 나아가는 방향 (단위 벡터)
	 * @param traveled  그 점이 출발해서 지금까지 나아간 거리
	 */
	public static boolean hidden(List<ShieldCut> cuts, Vec3 point, Vec3 direction, double traveled) {
		for (ShieldCut cut : cuts) {
			double back = traveled - cut.since;
			if (back > 0.0 && cut.plane.cross(point.subtract(direction.scale(back)), point, 0.0) >= 0.0) {
				return true;
			}
		}
		return false;
	}

	/** start에서 direction으로 뻗는 선이 처음 막히는 거리 (안 막히면 length). */
	public static double reach(List<ShieldCut> cuts, Vec3 start, Vec3 direction, double length) {
		double best = length;
		Vec3 end = start.add(direction.scale(length));
		for (ShieldCut cut : cuts) {
			double t = cut.plane.cross(start, end, 0.0);
			if (t >= 0.0) {
				best = Math.min(best, t * length);
			}
		}
		return best;
	}
}

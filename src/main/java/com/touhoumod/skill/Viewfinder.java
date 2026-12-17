package com.touhoumod.skill;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 카메라 뷰파인더 (하타테 "풀 파노라마 샷"). 화면 크기, 시야각 설정과 상관없이 서버와 화면이 같은 판정을 쓰도록,
 * 사각형을 "보는 방향 기준 좌우 halfWidth도, 위아래 halfHeight도" 각도 범위로 정한다.
 * 화면에는 이 각도를 화면 위치로 바꿔 사각형 테두리를 그린다 (클라이언트). 서버와 클라이언트가 같이 쓴다.
 *
 * @param halfWidthDeg  가운데에서 좌우 끝까지 각도 (도)
 * @param halfHeightDeg 가운데에서 위아래 끝까지 각도 (도)
 * @param range         찍을 수 있는 거리 (블록, 눈에서 대상 몸 가운데까지)
 */
public record Viewfinder(double halfWidthDeg, double halfHeightDeg, double range) {
	/** 보는 방향 기준 오른쪽, 위 방향 (화면 기울기 없음). [0] = 오른쪽, [1] = 위. */
	public static Vec3[] basis(Vec3 look) {
		Vec3 f = look.normalize();
		Vec3 right = f.cross(new Vec3(0.0, 1.0, 0.0));
		if (right.lengthSqr() < 1.0E-8) { // 바로 위나 아래를 볼 때
			right = new Vec3(1.0, 0.0, 0.0);
		}
		right = right.normalize();
		Vec3 up = right.cross(f).normalize();
		return new Vec3[] {right, up};
	}

	/** point가 뷰파인더 사각형 안에 보이는 방향인지 (거리, 가려짐은 보지 않음). */
	public boolean inFrame(Vec3 eye, Vec3 look, Vec3 point) {
		Vec3 f = look.normalize();
		Vec3[] b = basis(f);
		Vec3 d = point.subtract(eye);
		double forward = d.dot(f);
		if (forward <= 1.0E-4) {
			return false;
		}
		double yaw = Math.toDegrees(Math.atan2(Math.abs(d.dot(b[0])), forward));
		double pitch = Math.toDegrees(Math.atan2(Math.abs(d.dot(b[1])), forward));
		return yaw <= halfWidthDeg && pitch <= halfHeightDeg;
	}

	/**
	 * 대상이 찍히는지: 사거리 안이고, 몸의 여러 점(눈, 가운데, 발 근처) 중 하나라도 사각형 안에 보이면서
	 * 블록에 가려지지 않았는지.
	 */
	public boolean captures(Level level, Entity viewer, Vec3 eye, Vec3 look, Entity target) {
		AABB box = target.getBoundingBox();
		if (box.getCenter().distanceTo(eye) > range) {
			return false;
		}
		Vec3[] points = {target.getEyePosition(), box.getCenter(), new Vec3(box.getCenter().x, box.minY + 0.2,
				box.getCenter().z)};
		for (Vec3 point : points) {
			if (inFrame(eye, look, point) && level.clip(new ClipContext(eye, point, ClipContext.Block.COLLIDER,
					ClipContext.Fluid.NONE, viewer)).getType() == HitResult.Type.MISS) {
				return true;
			}
		}
		return false;
	}
}

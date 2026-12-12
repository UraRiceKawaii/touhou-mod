package com.touhoumod.skill;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 스킬 판정 공용 함수. 모든 판정은 "대상의 히트박스 어느 부분이든 범위에 들어오면 맞음" 기준이다.
 */
public final class SkillTargets {
	private SkillTargets() {
	}

	/** 중심 center, 반경 radius인 구 안의 생명체 (exclude 제외). */
	public static List<LivingEntity> inSphere(ServerLevel level, Entity exclude, Vec3 center, double radius) {
		double radiusSqr = radius * radius;
		return level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius),
				e -> isValidTarget(e, exclude) && e.getBoundingBox().distanceToSqr(center) <= radiusSqr);
	}

	/**
	 * 수평 방향으로 회전된 상자 안의 생명체 (exclude 제외).
	 *
	 * @param bottomCenter 상자 바닥면 중심
	 * @param forward      앞 방향 (수평 단위 벡터)
	 */
	public static List<LivingEntity> inOrientedBox(ServerLevel level, Entity exclude, Vec3 bottomCenter, Vec3 forward,
			double width, double thickness, double height) {
		Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
		double hw = width / 2.0;
		double ht = thickness / 2.0;
		// 회전된 상자를 감싸는 축 정렬 상자로 후보를 먼저 거른다.
		double reach = Math.sqrt(hw * hw + ht * ht);
		AABB broad = new AABB(bottomCenter.x - reach, bottomCenter.y, bottomCenter.z - reach,
				bottomCenter.x + reach, bottomCenter.y + height, bottomCenter.z + reach);

		return level.getEntitiesOfClass(LivingEntity.class, broad, e -> {
			if (!isValidTarget(e, exclude)) {
				return false;
			}
			AABB box = e.getBoundingBox();
			if (box.maxY < bottomCenter.y || box.minY > bottomCenter.y + height) {
				return false;
			}
			return overlapsXZ(box, bottomCenter, right, forward, hw, ht);
		});
	}

	/** 분리축 정리(SAT)로 수평면에서 회전된 사각형과 축 정렬 사각형이 겹치는지 검사. */
	private static boolean overlapsXZ(AABB box, Vec3 center, Vec3 right, Vec3 forward, double hw, double ht) {
		double ex = (box.maxX - box.minX) / 2.0;
		double ez = (box.maxZ - box.minZ) / 2.0;
		double dx = (box.minX + box.maxX) / 2.0 - center.x;
		double dz = (box.minZ + box.maxZ) / 2.0 - center.z;

		// 축 1, 2: 월드 X, Z
		if (Math.abs(dx) > hw * Math.abs(right.x) + ht * Math.abs(forward.x) + ex) return false;
		if (Math.abs(dz) > hw * Math.abs(right.z) + ht * Math.abs(forward.z) + ez) return false;
		// 축 3, 4: 상자의 좌우, 앞뒤
		if (Math.abs(dx * right.x + dz * right.z) > hw + ex * Math.abs(right.x) + ez * Math.abs(right.z)) return false;
		if (Math.abs(dx * forward.x + dz * forward.z) > ht + ex * Math.abs(forward.x) + ez * Math.abs(forward.z)) return false;
		return true;
	}

	private static boolean isValidTarget(LivingEntity e, Entity exclude) {
		return e != exclude && e.isAlive() && !e.isSpectator();
	}

	/** 스킬 데미지를 준다 (사용자의 플레이어 공격으로 처리). */
	public static boolean hurt(SkillContext context, LivingEntity target, float damage) {
		return target.hurtServer(context.level(), context.player().damageSources().playerAttack(context.player()), damage);
	}
}

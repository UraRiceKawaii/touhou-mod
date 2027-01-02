package com.touhoumod.skill;

import com.touhoumod.effect.HiddenBodies;
import com.touhoumod.team.Relations;
import com.touhoumod.combat.Knockbacks;
import com.touhoumod.respawn.Respawns;
import com.touhoumod.respawn.SpawnZones;
import com.touhoumod.skill.shield.ProjectileShields;
import com.touhoumod.skill.shield.ShieldCut;
import com.touhoumod.team.Teams;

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

	/**
	 * 앞쪽 반원(수평) 기둥 안의 생명체 (exclude 제외). 반원은 feet를 중심으로 forward 쪽 180도, 반지름 radius이고,
	 * 높이는 feet부터 height만큼. 히트박스가 조금이라도 걸치면 맞는다.
	 *
	 * @param forward 앞 방향 (수평 단위 벡터)
	 */
	public static List<LivingEntity> inHalfDisk(ServerLevel level, Entity exclude, Vec3 feet, Vec3 forward,
			double radius, double height) {
		AABB broad = new AABB(feet.x - radius, feet.y, feet.z - radius, feet.x + radius, feet.y + height,
				feet.z + radius);
		return level.getEntitiesOfClass(LivingEntity.class, broad, e -> {
			if (!isValidTarget(e, exclude)) {
				return false;
			}
			AABB box = e.getBoundingBox();
			if (box.maxY < feet.y || box.minY > feet.y + height) {
				return false;
			}
			return halfDiskDistanceSqr(box, feet, forward) <= radius * radius;
		});
	}

	/**
	 * 히트박스의 수평 사각형 중 앞쪽 반평면(forward 쪽)에 있는 부분과 중심 사이의 가장 가까운 거리 제곱.
	 * 앞쪽에 걸친 부분이 없으면 무한대.
	 */
	private static double halfDiskDistanceSqr(AABB box, Vec3 center, Vec3 forward) {
		// 사각형을 반평면 dot(p - center, forward) >= 0 으로 자른다 (Sutherland-Hodgman, 변 하나)
		double[][] rect = {{box.minX, box.minZ}, {box.maxX, box.minZ}, {box.maxX, box.maxZ}, {box.minX, box.maxZ}};
		List<double[]> poly = new java.util.ArrayList<>();
		for (int i = 0; i < 4; i++) {
			double[] a = rect[i];
			double[] b = rect[(i + 1) % 4];
			double da = (a[0] - center.x) * forward.x + (a[1] - center.z) * forward.z;
			double db = (b[0] - center.x) * forward.x + (b[1] - center.z) * forward.z;
			if (da >= 0) {
				poly.add(a);
			}
			if ((da >= 0) != (db >= 0)) {
				double t = da / (da - db);
				poly.add(new double[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t});
			}
		}
		if (poly.isEmpty()) {
			return Double.POSITIVE_INFINITY;
		}
		// 중심이 잘린 다각형 안이면 0, 아니면 변까지의 가장 가까운 거리
		boolean inside = true;
		double best = Double.POSITIVE_INFINITY;
		int n = poly.size();
		double sign = 0.0;
		for (int i = 0; i < n; i++) {
			double[] a = poly.get(i);
			double[] b = poly.get((i + 1) % n);
			double ex = b[0] - a[0];
			double ez = b[1] - a[1];
			double px = center.x - a[0];
			double pz = center.z - a[1];
			double cross = ex * pz - ez * px;
			if (Math.abs(cross) > 1.0E-12) {
				if (sign == 0.0) {
					sign = Math.signum(cross);
				} else if (Math.signum(cross) != sign) {
					inside = false;
				}
			}
			double len = ex * ex + ez * ez;
			double t = len <= 0.0 ? 0.0 : Math.max(0.0, Math.min(1.0, (px * ex + pz * ez) / len));
			double dx = px - ex * t;
			double dz = pz - ez * t;
			best = Math.min(best, dx * dx + dz * dz);
		}
		return inside ? 0.0 : best;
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

	/**
	 * 원기둥 안의 생명체 (exclude 제외). 원기둥은 start에서 axis 방향으로 length만큼 뻗고, 양 끝은 평평하다.
	 * 대상 히트박스가 원기둥에 조금이라도 닿으면 맞는다.
	 *
	 * @param start  원기둥 한쪽 끝면의 중심
	 * @param axis   원기둥 방향 (단위 벡터, 위아래 포함 아무 방향)
	 * @param radius 반경 (지름의 절반)
	 */
	public static List<LivingEntity> inCylinder(ServerLevel level, Entity exclude, Vec3 start, Vec3 axis,
			double radius, double length) {
		Vec3 end = start.add(axis.scale(length));
		AABB broad = new AABB(start, end).inflate(radius);
		return level.getEntitiesOfClass(LivingEntity.class, broad,
				e -> isValidTarget(e, exclude) && touchesCylinder(e.getBoundingBox(), start, axis, radius, length));
	}

	/** 원기둥 레이저에 맞은 대상({@link #inCylinder})이, 방패에 가려지지 않은 부분에도 닿는지. */
	public static boolean beamReaches(LivingEntity target, Vec3 start, Vec3 axis, double radius, double length,
			List<ShieldCut> cuts) {
		return cuts.isEmpty() || ProjectileShields.exposed(target, p -> {
			double along = p.subtract(start).dot(axis);
			return along >= 0.0 && along <= length
					&& p.distanceToSqr(start.add(axis.scale(along))) <= radius * radius;
		}, p -> ShieldCut.hidden(cuts, p, axis, p.subtract(start).dot(axis)));
	}

	/**
	 * 히트박스가 원기둥에 닿는지. 먼저 히트박스가 원기둥 길이 구간(양 끝면 사이)에 걸치는지 보고,
	 * 걸치는 구간 안에서 원기둥 중심축과 히트박스 사이 가장 가까운 거리가 반경 이하인지 본다.
	 * (축 위의 점에서 상자까지 거리는 볼록 함수라 삼분 탐색으로 최솟값을 찾는다.)
	 */
	private static boolean touchesCylinder(AABB box, Vec3 start, Vec3 axis, double radius, double length) {
		Vec3 center = box.getCenter();
		double ex = (box.maxX - box.minX) / 2.0;
		double ey = (box.maxY - box.minY) / 2.0;
		double ez = (box.maxZ - box.minZ) / 2.0;
		double along = center.subtract(start).dot(axis);
		double extent = ex * Math.abs(axis.x) + ey * Math.abs(axis.y) + ez * Math.abs(axis.z);
		double lo = Math.max(0.0, along - extent);
		double hi = Math.min(length, along + extent);
		if (lo > hi) {
			return false; // 원기둥 앞이나 뒤에 있음
		}
		for (int i = 0; i < 40 && hi - lo > 1.0E-4; i++) {
			double m1 = lo + (hi - lo) / 3.0;
			double m2 = hi - (hi - lo) / 3.0;
			if (box.distanceToSqr(start.add(axis.scale(m1))) <= box.distanceToSqr(start.add(axis.scale(m2)))) {
				hi = m2;
			} else {
				lo = m1;
			}
		}
		return box.distanceToSqr(start.add(axis.scale((lo + hi) / 2.0))) <= radius * radius;
	}

	/**
	 * 스킬이 맞힐 수 있는 대상인지 (살아 있음, 관전자 아님, 시전자 아님, 시전자와 같은 팀 아님).
	 * 모든 스킬의 데미지와 효과가 이 검사를 거치므로 같은 팀은 평타 외 모든 공격에서 빠진다.
	 */
	public static boolean isValidTarget(LivingEntity e, Entity exclude) {
		// 부활 직후 무적인 플레이어, 자기 팀 부활 지역 안에 있는 플레이어(상대 팀 시전자 기준)도 빠진다
		return e != exclude && e.isAlive() && !e.isSpectator() && !Respawns.isProtected(e)
				&& !HiddenBodies.untargetable(e)
				&& !SpawnZones.isSafeFrom(e, exclude)
				&& (exclude == null || !Relations.isAlly(e, exclude));
	}

	/** 스킬 데미지를 준다 (사용자의 플레이어 공격으로 처리). 스킬 데미지에는 기본 넉백이 없다 ({@link Knockbacks}). */
	public static boolean hurt(SkillContext context, LivingEntity target, float damage) {
		return Knockbacks.duringSkillDamage(() -> target.hurtServer(context.level(),
				context.player().damageSources().playerAttack(context.player()), damage));
	}
}

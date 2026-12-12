package com.touhoumod.skill;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 내 몸 중심 기준 반경 안(구 모양)의 다른 생명체에게 스킬 데미지를 준다. 나 자신은 제외.
 * 대상의 몸(히트박스) 어느 부분이든 구 안에 들어오면 맞는다.
 */
public class AreaDamageSkill implements Skill {
	private final double radius;

	public AreaDamageSkill(double radius) {
		this.radius = radius;
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		ServerLevel level = context.level();
		float damage = context.skillDamage();
		Vec3 center = player.getBoundingBox().getCenter();
		double radiusSqr = radius * radius;

		List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class,
				new AABB(center, center).inflate(radius),
				e -> e != player && e.isAlive() && !e.isSpectator()
						// 히트박스에서 중심에 가장 가까운 점까지의 거리
						&& e.getBoundingBox().distanceToSqr(center) <= radiusSqr);

		for (LivingEntity target : targets) {
			target.hurtServer(level, player.damageSources().playerAttack(player), damage);
		}

		spawnSphere(level, center);
		level.playSound(null, center.x, center.y, center.z,
				SoundEvents.BREEZE_WIND_CHARGE_BURST, SoundSource.PLAYERS, 1.0f, 1.0f);
		return true;
	}

	/** 판정 범위를 보여 주는 구 모양 파티클 (피보나치 구 분포로 고르게 배치). */
	private void spawnSphere(ServerLevel level, Vec3 center) {
		int points = Math.max(48, (int) (radius * radius * 10));
		double goldenAngle = Math.PI * (3.0 - Math.sqrt(5.0));
		for (int i = 0; i < points; i++) {
			double y = 1.0 - 2.0 * (i + 0.5) / points;
			double r = Math.sqrt(1.0 - y * y);
			double theta = goldenAngle * i;
			level.sendParticles(ParticleTypes.ENCHANTED_HIT,
					center.x + Math.cos(theta) * r * radius,
					center.y + y * radius,
					center.z + Math.sin(theta) * r * radius,
					1, 0.0, 0.0, 0.0, 0.0);
		}
		level.sendParticles(ParticleTypes.SWEEP_ATTACK, center.x, center.y, center.z, 6,
				radius * 0.4, radius * 0.3, radius * 0.4, 0.0);
	}
}

package com.touhoumod.skill;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * 바라보는 방향 그대로(위아래 포함) 대시. 땅과 공중 모두 사용 가능.
 * 몇 틱에 걸쳐 직선으로 이동하며 그동안은 중력이 없다. 벽이나 땅에 닿으면 그 자리에서 멈춘다.
 * 실제 이동은 {@link DashManager}가 매 틱 처리한다.
 */
public class DashSkill implements Skill {
	private static final int DEFAULT_DURATION_TICKS = 4;

	private final double distance;
	private final int durationTicks;

	public DashSkill(double distance) {
		this(distance, DEFAULT_DURATION_TICKS);
	}

	/**
	 * @param distance      이동 거리(블록)
	 * @param durationTicks 이동에 걸리는 시간(틱, 20틱 = 1초)
	 */
	public DashSkill(double distance, int durationTicks) {
		this.distance = distance;
		this.durationTicks = Math.max(1, durationTicks);
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		ServerLevel level = context.level();

		// 바라보는 방향 그대로 (위를 보면 위로, 아래를 보면 아래로)
		Vec3 direction = player.getLookAngle().normalize();

		if (!DashManager.start(player, direction, distance, durationTicks)) {
			return false; // 바로 앞이 막혀 있으면 발동하지 않음 (쿨타임도 안 돎)
		}

		Vec3 from = player.position();
		level.sendParticles(ParticleTypes.CLOUD, from.x, from.y + 0.2, from.z, 8, 0.2, 0.1, 0.2, 0.02);
		level.playSound(null, from.x, from.y, from.z, SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 0.8f, 1.2f);
		return true;
	}
}

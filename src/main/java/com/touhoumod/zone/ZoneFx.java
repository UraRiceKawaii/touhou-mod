package com.touhoumod.zone;

import com.touhoumod.skill.fx.FxShapes;
import com.touhoumod.team.ZoneTeam;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** 점령지 파티클 이펙트 (작은 이펙트라 파티클로 그림). 소리는 {@link ZoneConfig}. */
final class ZoneFx {
	private ZoneFx() {
	}

	/** 점령 성공: 기둥 주변에서 팀 색 빛 줄기가 사방으로 크게 터지고, 바닥 테두리를 따라 빛이 솟는다. */
	static void captured(ServerLevel level, CaptureZone zone, ZoneTeam team) {
		RandomSource random = level.getRandom();
		Vec3 base = zone.pillarBase();
		Vec3 core = base.add(0.0, ZoneConfig.PILLAR_HEIGHT / 2.0, 0.0);
		int color = team.rgb();
		for (int i = 0; i < ZoneConfig.SUCCESS_PARTICLES; i++) {
			// 위쪽으로 치우친 무작위 방향
			double yaw = random.nextDouble() * Math.PI * 2.0;
			double pitch = Math.asin(random.nextDouble() * 1.6 - 0.6);
			Vec3 dir = new Vec3(Math.cos(yaw) * Math.cos(pitch), Math.sin(pitch), Math.sin(yaw) * Math.cos(pitch));
			double distance = 2.5 + random.nextDouble() * 3.5;
			int tint = random.nextFloat() < 0.25 ? FxShapes.lerpColor(color, 0xFFFFFF, 0.6) : color;
			FxShapes.glow(level, core.add(dir.scale(0.4)), core.add(dir.scale(distance)), tint,
					10 + random.nextInt(8), true);
		}
		// 기둥을 타고 오르는 빛
		for (int i = 0; i < 24; i++) {
			double angle = Math.PI * 2.0 * i / 24;
			Vec3 from = base.add(Math.cos(angle) * 0.7, 0.0, Math.sin(angle) * 0.7);
			FxShapes.glow(level, from, from.add(0.0, ZoneConfig.PILLAR_HEIGHT + 2.5, 0.0), color, 14, true);
		}
	}

	/** 바닥 한 겹이 바뀜: 그 겹의 블록마다 팀 색 빛이 짧게 올라온다. */
	static void ringClaimed(ServerLevel level, CaptureZone zone, int ring, ZoneTeam team) {
		RandomSource random = level.getRandom();
		for (BlockPos pos : zone.ringCells(ring)) {
			Vec3 from = new Vec3(pos.getX() + 0.2 + random.nextDouble() * 0.6, pos.getY() + 1.02,
					pos.getZ() + 0.2 + random.nextDouble() * 0.6);
			Vec3 to = from.add(0.0, ZoneConfig.RING_PARTICLE_RISE * (0.6 + random.nextDouble() * 0.4), 0.0);
			FxShapes.glow(level, from, to, team.rgb(), ZoneConfig.RING_PARTICLE_TICKS, false);
		}
	}

	/** 바닥 한 겹이 회색으로 돌아감 (상대 팀이 뺏는 중): 그 겹의 블록마다 회색 빛이 위에서 바닥으로 짧게 내려앉는다. */
	static void ringReleased(ServerLevel level, CaptureZone zone, int ring) {
		RandomSource random = level.getRandom();
		for (BlockPos pos : zone.ringCells(ring)) {
			Vec3 to = new Vec3(pos.getX() + 0.2 + random.nextDouble() * 0.6, pos.getY() + 1.02,
					pos.getZ() + 0.2 + random.nextDouble() * 0.6);
			Vec3 from = to.add(0.0, ZoneConfig.RING_RELEASE_PARTICLE_DROP * (0.6 + random.nextDouble() * 0.4), 0.0);
			FxShapes.glow(level, from, to, ZoneConfig.RING_RELEASE_PARTICLE_RGB, ZoneConfig.RING_RELEASE_PARTICLE_TICKS,
					false);
		}
	}
}

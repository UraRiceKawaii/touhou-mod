package com.touhoumod.skill;

import com.touhoumod.effect.HiddenBodies;
import com.touhoumod.team.Relations;
import com.touhoumod.respawn.SpawnZones;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.team.Teams;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 아군 뒤로 순간이동 (일반 스킬). 커서로 가리킨 같은 팀 플레이어의 바로 뒤(그 아군이 바라보는 방향의 반대쪽)로 즉시 이동한다.
 *
 * <ul>
 *   <li>사거리 안, 벽이나 블록에 가려지지 않은 아군만. 조준이 쉽도록 아군 몸 판정을 {@code aimMargin}만큼 넓혀서 본다.
 *       여러 명이 걸리면 커서 방향으로 가장 가까운 아군.</li>
 *   <li>도착 위치가 블록 안이면 가장 가까운 안전한 위치(발밑에 블록이 있고 머리 위 2칸이 빈 곳)로 옮긴다.</li>
 *   <li>아군을 가리키지 않았거나, 안전한 위치를 못 찾았거나, 도착 위치가 상대 팀 부활 지역 안이면
 *       아무 일도 일어나지 않는다 (내부 쿨타임도 돌지 않음).</li>
 * </ul>
 */
public final class AllyBlinkSkill implements Skill {
	/**
	 * 이펙트 설정 (출발 위치와 도착 위치 모두에).
	 *
	 * @param mist      안개처럼 흩어지는 파티클 목록 (density = 한 번에 뿌리는 개수)
	 * @param spread    파티클이 퍼지는 범위 (블록)
	 * @param departure 출발 위치 소리
	 * @param arrival   도착 위치 소리
	 */
	public record Effects(List<ParticleFx> mist, double spread, SoundLayers departure, SoundLayers arrival) {
	}

	/** 안전한 위치를 찾는 범위: 수평 반경, 위아래 칸 수. */
	private static final int SEARCH_RADIUS = 3;
	private static final int SEARCH_HEIGHT = 3;

	private final double range;
	private final double aimMargin;
	private final double behindDistance;
	private final Effects fx;

	/**
	 * @param range          사거리 (블록, 눈에서 아군 몸까지)
	 * @param aimMargin      조준 여유: 아군 몸 판정을 사방으로 넓히는 거리 (블록)
	 * @param behindDistance 아군 뒤로 떨어지는 거리 (블록)
	 */
	public AllyBlinkSkill(double range, double aimMargin, double behindDistance, Effects fx) {
		this.range = range;
		this.aimMargin = aimMargin;
		this.behindDistance = behindDistance;
		this.fx = fx;
	}

	@Override
	public boolean usableInSpawnZone() {
		return true;
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		ServerLevel level = context.level();
		ServerPlayer ally = findAlly(player, level);
		if (ally == null) {
			return false;
		}
		Vec3 destination = findSafe(player, level, behind(ally)).orElse(null);
		if (destination == null || SpawnZones.blocks(player, boxAt(player, destination))) {
			return false;
		}

		Vec3 from = player.position();
		effects(level, from, player.getBbHeight(), fx.departure());
		player.teleportTo(level, destination.x, destination.y, destination.z, Set.of(), player.getYRot(),
				player.getXRot(), true);
		player.setDeltaMovement(Vec3.ZERO);
		player.resetFallDistance();
		player.needsSync = true;
		effects(level, destination, player.getBbHeight(), fx.arrival());
		return true;
	}

	/** 커서로 가리킨 아군 (넓힌 몸 판정에 시선이 닿고, 사거리 안이며, 블록에 가려지지 않음). 없으면 null. */
	private ServerPlayer findAlly(ServerPlayer player, ServerLevel level) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getViewVector(1.0f).scale(range + aimMargin));
		ServerPlayer best = null;
		double bestDistance = Double.MAX_VALUE;
		for (ServerPlayer ally : level.players()) {
			if (ally == player || !Relations.isAlly(player, ally) || !ally.isAlive() || ally.isSpectator()
					|| HiddenBodies.hidden(ally)) {
				continue;
			}
			AABB box = ally.getBoundingBox().inflate(aimMargin);
			Optional<Vec3> hit = box.clip(eye, end);
			if (hit.isEmpty()) {
				continue;
			}
			double distance = hit.get().distanceTo(eye);
			if (distance > range || distance >= bestDistance || !visible(level, player, eye, ally)) {
				continue;
			}
			best = ally;
			bestDistance = distance;
		}
		return best;
	}

	/** 눈에서 아군의 눈, 몸 가운데, 발 중 하나라도 블록에 가려지지 않고 보이는지. */
	private static boolean visible(ServerLevel level, ServerPlayer player, Vec3 eye, ServerPlayer ally) {
		Vec3[] points = {ally.getEyePosition(), ally.getBoundingBox().getCenter(), ally.position().add(0.0, 0.2, 0.0)};
		for (Vec3 point : points) {
			HitResult hit = level.clip(new ClipContext(eye, point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
					player));
			if (hit.getType() == HitResult.Type.MISS) {
				return true;
			}
		}
		return false;
	}

	/** 아군이 바라보는 수평 방향의 반대쪽으로 behindDistance만큼 떨어진 발 위치. */
	private Vec3 behind(ServerPlayer ally) {
		double yaw = Math.toRadians(ally.getYRot());
		Vec3 forward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
		return ally.position().subtract(forward.scale(behindDistance));
	}

	/**
	 * 도착 위치. 그 자리가 블록과 겹치지 않으면 그대로 (공중이어도 된다),
	 * 겹치면 주변에서 가장 가까운 안전한 위치(발밑에 블록이 있고 머리 위 2칸이 빈 곳). 상대 팀 부활 지역 안은 고르지 않는다.
	 */
	private static Optional<Vec3> findSafe(ServerPlayer player, ServerLevel level, Vec3 target) {
		if (level.noCollision(player, boxAt(player, target))) {
			return Optional.of(target);
		}
		BlockPos origin = BlockPos.containing(target);
		List<Vec3> candidates = new ArrayList<>();
		for (int dx = -SEARCH_RADIUS; dx <= SEARCH_RADIUS; dx++) {
			for (int dz = -SEARCH_RADIUS; dz <= SEARCH_RADIUS; dz++) {
				for (int dy = -SEARCH_HEIGHT; dy <= SEARCH_HEIGHT; dy++) {
					BlockPos feet = origin.offset(dx, dy, dz);
					BlockPos below = feet.below();
					if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) {
						continue; // 발밑에 블록이 없음
					}
					double floor = below.getY() + level.getBlockState(below).getCollisionShape(level, below).max(
							Direction.Axis.Y);
					Vec3 pos = new Vec3(feet.getX() + 0.5, Math.max(feet.getY(), floor), feet.getZ() + 0.5);
					if (pos.y - feet.getY() > 0.5) {
						continue;
					}
					candidates.add(pos);
				}
			}
		}
		candidates.sort(Comparator.comparingDouble(pos -> pos.distanceToSqr(target)));
		for (Vec3 pos : candidates) {
			AABB box = boxAt(player, pos);
			// 머리 위 2칸이 비어 있는지 = 서 있는 몸 크기(키 1.8) 자리에 블록이 없는지
			if (level.noCollision(player, box) && !SpawnZones.blocks(player, box)) {
				return Optional.of(pos);
			}
		}
		return Optional.empty();
	}

	/** 발 위치 pos에 섰을 때의 몸 판정 (서 있는 자세 기준). */
	private static AABB boxAt(ServerPlayer player, Vec3 pos) {
		return player.getDimensions(Pose.STANDING).makeBoundingBox(pos);
	}

	private void effects(ServerLevel level, Vec3 feet, double height, SoundLayers sound) {
		for (ParticleFx particle : fx.mist()) {
			if (!particle.isNone()) {
				level.sendParticles(particle.particle(), feet.x, feet.y + height * 0.5, feet.z,
						(int) Math.round(particle.density()), fx.spread(), height * 0.4, fx.spread(), 0.02);
			}
		}
		sound.play(level, feet);
	}
}

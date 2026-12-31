package com.touhoumod.effect;

import com.touhoumod.respawn.DeathCleanup;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 사진 속 멈춤({@link ModEffects#PHOTO_FREEZE}): 찍힌 순간의 위치에 완전히 멈춰 있게 한다 (하타테 "풀 파노라마 샷"의 기절).
 *
 * <ul>
 *   <li>중력을 끈다: 공중에 떠 있었으면 그 높이에 그대로 떠 있다.</li>
 *   <li>매 틱 속도를 0으로: 밀려나거나 미끄러지지 않는다. 넉백은 효과의 넉백 저항으로 막는다.</li>
 *   <li>그래도 위치가 바뀌면(지연 시간, 폭발 등) 멈춘 위치로 되돌린다.</li>
 *   <li>효과가 끝나면(시간 만료, 효과 제거) 중력을 원래대로 돌리고 속도와 낙하 거리를 0으로:
 *       떨어지는 속도는 0부터 다시 시작한다.</li>
 *   <li>죽으면 공통 사망 정리({@link DeathCleanup})에서 부활 텔레포트 전에 바로 풀린다. 멈춘 사이 부활했으면
 *       멈춘 위치로 되돌리지 않고, 죽었거나 방금 부활한 대상에게는 걸리지 않는다 ({@link MotionGuard}).</li>
 * </ul>
 * 이동, 행동, 시야는 같이 걸리는 기절({@link Dazes})이 막는다. 다른 기절에는 걸리지 않는다 (중력 그대로).
 */
public final class PhotoFreezes {
	/** 이만큼(블록) 넘게 벗어나면 되돌린다. */
	private static final double POSITION_TOLERANCE = 0.01;

	/**
	 * @param level        멈춘 월드
	 * @param pos          멈춘 위치
	 * @param hadNoGravity 멈추기 전에 이미 중력이 꺼져 있었는지 (풀 때 원래대로 돌린다)
	 * @param life         멈춘 생명 ({@link MotionGuard#life}). 그 사이 죽어 부활했으면 이 멈춤은 버린다
	 */
	private record Anchor(ServerLevel level, Vec3 pos, boolean hadNoGravity, int life) {
	}

	private static final Map<LivingEntity, Anchor> FROZEN = new HashMap<>();

	private PhotoFreezes() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(PhotoFreezes::tick);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			for (LivingEntity entity : List.copyOf(FROZEN.keySet())) {
				release(entity);
			}
			FROZEN.clear();
		});
		// 죽으면 (부활 텔레포트 전에) 바로 푼다: 부활 지점에서 죽은 자리로 되돌리지 않게
		DeathCleanup.EVENT.register(PhotoFreezes::release);
	}

	/**
	 * seconds초 동안 지금 위치에 멈춘다. 이미 멈춰 있으면 시간만 늘리고 멈춘 위치는 그대로.
	 * 죽었거나 이번 틱에 부활한 대상에게는 걸지 않는다 ({@link MotionGuard}).
	 */
	public static void apply(LivingEntity target, double seconds) {
		if (!(target.level() instanceof ServerLevel level) || !MotionGuard.canCrowdControl(target)) {
			return;
		}
		Anchor anchor = FROZEN.get(target);
		int life = MotionGuard.life(target);
		if (anchor == null || anchor.level() != level || anchor.life() != life) {
			boolean hadNoGravity = anchor != null ? anchor.hadNoGravity() : target.isNoGravity();
			FROZEN.put(target, new Anchor(level, target.position(), hadNoGravity, life));
		}
		ModEffects.apply(target, ModEffects.PHOTO_FREEZE, seconds);
		hold(target);
	}

	private static void tick(MinecraftServer server) {
		if (FROZEN.isEmpty()) {
			return;
		}
		for (Map.Entry<LivingEntity, Anchor> entry : new ArrayList<>(FROZEN.entrySet())) {
			LivingEntity entity = entry.getKey();
			Anchor anchor = entry.getValue();
			// 효과가 끝났거나, 멈춘 사이 죽어서 부활했으면 아무 데도 옮기지 않고 푼다
			if (!MotionGuard.stillSameLife(entity, anchor.life()) || !entity.hasEffect(ModEffects.PHOTO_FREEZE)
					|| entity.level() != anchor.level()) {
				release(entity);
				continue;
			}
			hold(entity);
			if (entity.position().distanceToSqr(anchor.pos()) > POSITION_TOLERANCE * POSITION_TOLERANCE) {
				moveBack(entity, anchor.pos());
			}
		}
	}

	/** 중력 끄기, 속도 0, 낙하 거리 0. */
	private static void hold(LivingEntity entity) {
		entity.setNoGravity(true);
		entity.setDeltaMovement(Vec3.ZERO);
		entity.resetFallDistance();
		entity.needsSync = true;
	}

	private static void moveBack(LivingEntity entity, Vec3 pos) {
		if (entity instanceof ServerPlayer player) {
			player.connection.teleport(new PositionMoveRotation(pos, Vec3.ZERO, player.getYRot(), player.getXRot()),
					Set.of());
		} else {
			entity.setPos(pos);
			entity.needsSync = true;
		}
	}

	/**
	 * 멈춤을 푼다: 중력을 원래대로, 속도와 낙하 거리는 0 (떨어지는 속도가 0부터 다시 시작).
	 * 위치는 건드리지 않는다. 멈춰 있지 않으면 아무것도 하지 않는다.
	 */
	private static void release(LivingEntity entity) {
		Anchor anchor = FROZEN.remove(entity);
		if (anchor == null) {
			return;
		}
		entity.removeEffect(ModEffects.PHOTO_FREEZE);
		entity.setNoGravity(anchor.hadNoGravity());
		entity.setDeltaMovement(Vec3.ZERO);
		entity.resetFallDistance();
		entity.needsSync = true;
	}
}

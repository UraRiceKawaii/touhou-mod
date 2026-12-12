package com.touhoumod.skill;

import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 진행 중인 대시를 매 서버 틱마다 이동시킨다.
 * 대시 중에는 중력을 끄고 정해진 직선 경로를 따라 움직이며, 끝나면 속도 0에서 자연스럽게 떨어진다.
 */
public final class DashManager {
	private static final double COLLISION_STEP = 0.05;

	private static final Map<UUID, DashState> ACTIVE = new HashMap<>();

	private DashManager() {
	}

	private static final class DashState {
		final ServerLevel level;
		final Vec3 direction;
		final double speedPerTick;
		Vec3 position; // 대시 경로상 현재 위치 (클라이언트 입력에 흔들리지 않도록 서버가 직접 관리)
		double remaining;
		int ticksLeft;

		DashState(ServerLevel level, Vec3 direction, Vec3 start, double distance, int durationTicks) {
			this.level = level;
			this.direction = direction;
			this.position = start;
			this.speedPerTick = distance / durationTicks;
			this.remaining = distance;
			this.ticksLeft = durationTicks;
		}
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(DashManager::tick);
		ServerPlayerEvents.LEAVE.register(DashManager::stop);
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			ACTIVE.remove(oldPlayer.getUUID());
			newPlayer.setNoGravity(false);
		});
		// 대시 도중 서버가 꺼졌던 경우를 대비해 접속 시 중력을 되돌린다.
		ServerPlayerEvents.JOIN.register(player -> player.setNoGravity(false));
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (ACTIVE.containsKey(player.getUUID())) {
					player.setNoGravity(false);
				}
			}
			ACTIVE.clear();
		});
	}

	/** 대시를 시작한다. 바로 앞이 막혀 있으면 false. */
	public static boolean start(ServerPlayer player, Vec3 direction, double distance, int durationTicks) {
		if (player.isPassenger() || freeDistance(player, player.position(), direction, COLLISION_STEP) <= 0.0) {
			return false;
		}
		ACTIVE.put(player.getUUID(), new DashState(player.level(), direction, player.position(), distance, durationTicks));
		player.setNoGravity(true);
		player.resetFallDistance();
		return true;
	}

	public static boolean isDashing(ServerPlayer player) {
		return ACTIVE.containsKey(player.getUUID());
	}

	public static void stop(ServerPlayer player) {
		if (ACTIVE.remove(player.getUUID()) != null) {
			player.setNoGravity(false);
		}
	}

	private static void tick(MinecraftServer server) {
		Iterator<Map.Entry<UUID, DashState>> it = ACTIVE.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, DashState> entry = it.next();
			DashState state = entry.getValue();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());

			if (player == null || !player.isAlive() || player.level() != state.level || player.isPassenger()) {
				if (player != null) {
					player.setNoGravity(false);
				}
				it.remove();
				continue;
			}

			double want = Math.min(state.speedPerTick, state.remaining);
			double moved = freeDistance(player, state.position, state.direction, want);
			Vec3 target = state.position.add(state.direction.scale(moved));
			state.position = target;

			// 위치는 절대값, 속도는 0으로 맞추고, 시선은 그대로 둔다.
			player.connection.teleport(new PositionMoveRotation(target, Vec3.ZERO, 0.0f, 0.0f), Relative.ROTATION);
			player.resetFallDistance();
			state.level.sendParticles(ParticleTypes.CLOUD, target.x, target.y + 0.5, target.z, 2, 0.1, 0.2, 0.1, 0.0);

			state.remaining -= moved;
			state.ticksLeft--;
			boolean blocked = moved + 1.0E-6 < want;
			if (blocked || state.remaining <= 1.0E-6 || state.ticksLeft <= 0) {
				player.setNoGravity(false); // 속도 0인 상태에서 중력이 돌아오므로 자연스럽게 떨어진다
				it.remove();
			}
		}
	}

	/** from 위치에서 direction으로 최대 maxDistance까지 부딪히지 않고 갈 수 있는 거리. */
	private static double freeDistance(ServerPlayer player, Vec3 from, Vec3 direction, double maxDistance) {
		AABB box = player.getBoundingBox().move(from.subtract(player.position()));
		double reached = 0.0;
		for (double d = Math.min(COLLISION_STEP, maxDistance); d <= maxDistance + 1.0E-6; d += COLLISION_STEP) {
			double step = Math.min(d, maxDistance);
			if (!player.level().noCollision(player, box.move(direction.scale(step)))) {
				break;
			}
			reached = step;
		}
		return reached;
	}
}

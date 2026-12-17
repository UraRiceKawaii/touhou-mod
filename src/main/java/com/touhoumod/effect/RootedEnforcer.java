package com.touhoumod.effect;

import com.touhoumod.respawn.DeathCleanup;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 고정됨(ROOTED)의 서버 쪽 강제.
 *
 * <p>클라이언트도 고정됨이면 이동 입력과 시야 회전을 막지만(클라이언트 Mixin), 멀티에서는
 * 효과가 클라이언트에 도착하기 전(지연 시간 동안) 움직인 것이나 수영, 사다리, 수정된 클라이언트처럼
 * 속도 속성을 무시하는 이동이 있을 수 있다. 그래서 서버가 매 틱 고정된 위치와 시선을 기억해 두고,
 * 벗어나면 그 자리로 되돌린다.
 *
 * <ul>
 *   <li>수평 위치: 고정 시작 위치에서 벗어날 수 없음</li>
 *   <li>높이: 떨어지는 것(아래로)은 허용, 위로 올라가는 것은 불가</li>
 *   <li>시선: 고정 시작 시점의 방향으로 유지</li>
 *   <li>고정 중에 죽으면 고정을 버린다 ({@link MotionGuard}, {@link DeathCleanup}): 부활 위치를 덮어쓰지 않는다.</li>
 * </ul>
 */
public final class RootedEnforcer {
	/** 이만큼(블록) 넘게 벗어나면 되돌린다. 부동소수점 오차 정도는 봐준다. */
	private static final double POSITION_TOLERANCE = 0.01;
	/** 이만큼(도) 넘게 돌아가면 되돌린다. */
	private static final float ROTATION_TOLERANCE = 0.5f;

	private record Anchor(ServerLevel level, double x, double y, double z, float yRot, float xRot, int life) {
		Anchor withY(double newY) {
			return new Anchor(level, x, newY, z, yRot, xRot, life);
		}
	}

	private static final Map<UUID, Anchor> ANCHORS = new HashMap<>();

	private RootedEnforcer() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(RootedEnforcer::tick);
		ServerPlayerEvents.LEAVE.register(player -> ANCHORS.remove(player.getUUID()));
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> ANCHORS.remove(oldPlayer.getUUID()));
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> ANCHORS.clear());
		// 죽으면 (부활 텔레포트 전에) 고정 위치를 버린다: 부활 지점에서 죽은 자리로 되돌리지 않게
		DeathCleanup.EVENT.register(entity -> ANCHORS.remove(entity.getUUID()));
	}

	private static void tick(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			UUID id = player.getUUID();
			Anchor existing = ANCHORS.get(id);
			if (!player.isAlive() || player.isSpectator() || player.isPassenger()
					|| !player.hasEffect(ModEffects.ROOTED)
					|| (existing != null && !MotionGuard.stillSameLife(player, existing.life()))) {
				// 효과가 끝났거나, 고정 중에 죽어서 부활했으면 아무 데도 옮기지 않고 고정을 버린다
				ANCHORS.remove(id);
				continue;
			}

			Anchor anchor = ANCHORS.get(id);
			if (anchor == null || anchor.level() != player.level()) {
				// 고정이 막 시작됨: 서버가 알고 있는 지금 위치와 시선을 기준으로 삼는다.
				ANCHORS.put(id, new Anchor(player.level(), player.getX(), player.getY(), player.getZ(),
						player.getYRot(), player.getXRot(), MotionGuard.life(player)));
				continue;
			}

			// 떨어지는 것은 허용: 내려간 높이를 새 기준으로 삼는다.
			if (player.getY() < anchor.y()) {
				anchor = anchor.withY(player.getY());
				ANCHORS.put(id, anchor);
			}

			double dx = player.getX() - anchor.x();
			double dz = player.getZ() - anchor.z();
			boolean movedHorizontally = dx * dx + dz * dz > POSITION_TOLERANCE * POSITION_TOLERANCE;
			boolean movedUp = player.getY() > anchor.y() + POSITION_TOLERANCE;
			boolean turned = Math.abs(Mth.wrapDegrees(player.getYRot() - anchor.yRot())) > ROTATION_TOLERANCE
					|| Math.abs(player.getXRot() - anchor.xRot()) > ROTATION_TOLERANCE;

			if (movedHorizontally || movedUp || turned) {
				// 위치, 시선 모두 절대값으로 되돌리고 속도는 0으로.
				player.connection.teleport(new PositionMoveRotation(new Vec3(anchor.x(), anchor.y(), anchor.z()),
						Vec3.ZERO, anchor.yRot(), anchor.xRot()), Set.of());
			}
		}
	}
}

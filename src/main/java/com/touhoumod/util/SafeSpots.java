package com.touhoumod.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 블록을 크게 바꾼 뒤(부활 구역, 맵 설치) 플레이어가 블록 안에 갇히지 않게 옮기는 도구.
 * 안전한 위치 = 발밑 블록에 밟을 면이 있고, 발과 머리 두 칸에 부딪히는 블록이 없는 곳.
 */
public final class SafeSpots {
	/** 위쪽으로 안전한 위치를 찾는 최대 높이 (블록). */
	private static final int SEARCH_UP = 64;

	private SafeSpots() {
	}

	/** area 안에 있는 플레이어 중 블록에 끼인 사람을 바로 위쪽의 안전한 위치로 옮긴다. */
	public static void unstickPlayers(ServerLevel level, AABB area) {
		List<ServerPlayer> players = List.copyOf(level.players());
		for (ServerPlayer player : players) {
			if (player.isSpectator() || !player.getBoundingBox().intersects(area)) {
				continue;
			}
			if (!level.noCollision(player, player.getBoundingBox())) {
				Vec3 pos = player.position();
				BlockPos start = BlockPos.containing(pos);
				for (int dy = 0; dy <= SEARCH_UP; dy++) {
					BlockPos feet = start.above(dy);
					if (isSafe(level, feet)) {
						moveTo(player, level, new Vec3(pos.x, feet.getY(), pos.z));
						break;
					}
				}
			}
		}
	}

	/** feet 칸에 설 수 있는지: 발밑 블록에 위쪽 면이 있고, 발과 머리 칸이 비었다. */
	public static boolean isSafe(ServerLevel level, BlockPos feet) {
		BlockPos below = feet.below();
		return level.isInWorldBounds(feet)
				&& level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)
				&& level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
				&& level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
	}

	/**
	 * 플레이어를 옮기고 남은 속도를 지운다. 시야 방향은 건드리지 않는다 (회전은 상대값 0으로 보내 클라이언트가 돌리던
	 * 방향을 그대로 쓴다). 서버가 방향을 정해서 덮어쓰면 마우스로 돌리던 회전과 부딪혀 시야가 이상하게 돈다.
	 */
	public static void moveTo(ServerPlayer player, ServerLevel level, Vec3 pos) {
		player.teleportTo(level, pos.x, pos.y, pos.z, Relative.ROTATION, 0.0f, 0.0f, true);
		player.setDeltaMovement(Vec3.ZERO);
		player.resetFallDistance();
		player.needsSync = true;
	}
}

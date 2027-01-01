package com.touhoumod.ffa;

import com.touhoumod.effect.ForcedMoves;
import com.touhoumod.match.Match;
import com.touhoumod.match.MatchModes;
import com.touhoumod.team.Relations;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 개인전 경계 = 보이지 않는 벽. 블록을 놓지 않고, 움직일 때 충돌 계산에 벽 모양을 더한다 (팀 부활 지역 벽과 같은 방식,
 * {@code mixin/SpawnAreaWallMixin}). 플레이어 이동은 클라이언트가 계산하고 서버가 확인하므로 양쪽이 같은 벽을 가진다.
 *
 * <ul>
 *   <li>개인전 게임 중(과 시작 카운트다운 중), 범위 안에 있는 참가자(관전 아님)만 막힌다.</li>
 *   <li>걷기, 점프, 넉백은 충돌로 막히고, 돌진과 순간이동 스킬은 도착 자리 검사({@link #blocks})로 막힌다.
 *       그래도 밖에 나가 있으면(서버 확인) 가장 가까운 부활 지점으로 돌려보낸다.</li>
 *   <li>바닥(범위 바닥 아래)도 막는다.</li>
 *   <li>가까이 가면 붉게 보이는 것은 클라이언트가 그린다.</li>
 * </ul>
 */
public final class FfaWalls {
	/**
	 * 벽 범위 (블록 경계 좌표).
	 *
	 * @param dimension 차원 id
	 */
	public record Bounds(String dimension, double minX, double maxX, double minZ, double maxZ, double floorY) {
		public static Bounds of(FfaArena arena) {
			return new Bounds(arena.dimension().identifier().toString(), arena.minX(), arena.maxX() + 1.0,
					arena.minZ(), arena.maxZ() + 1.0, arena.floorY());
		}

		public static Bounds of(String dimension, int minX, int maxX, int minZ, int maxZ, int floorY) {
			return new Bounds(dimension, minX, maxX + 1.0, minZ, maxZ + 1.0, floorY);
		}

		/** 상자가 범위 안에 있는지 (가로와 바닥). */
		public boolean contains(AABB box) {
			return box.minX >= minX - 1.0E-4 && box.maxX <= maxX + 1.0E-4 && box.minZ >= minZ - 1.0E-4
					&& box.maxZ <= maxZ + 1.0E-4 && box.minY >= floorY - 1.0E-4;
		}

		public boolean containsXZ(double x, double z) {
			return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
		}
	}

	/** 지금 막고 있는 벽 (없으면 null). 서버와 클라이언트가 각자 가진다. */
	private static volatile Bounds server;
	private static volatile Bounds client;

	private FfaWalls() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(FfaWalls::tick);
	}

	/** 서버: 지금 벽이 있어야 하는지 다시 정한다 ({@link FfaArenas#syncAll}이 부름). */
	static void update(MinecraftServer mcServer) {
		boolean on = MatchModes.isFfa() && (Match.isRunning() || FfaReview.countingDown());
		Optional<FfaArena> arena = FfaArenas.arena(mcServer);
		server = on && arena.isPresent() ? Bounds.of(arena.get()) : null;
	}

	/** 클라이언트: 서버가 보낸 벽 (없으면 null). */
	public static void setClient(Bounds bounds) {
		client = bounds;
	}

	/** 벽이 지금 막고 있는지. */
	public static boolean active(boolean clientSide) {
		return (clientSide ? client : server) != null;
	}

	/** 지금 막고 있는 벽 (없으면 null). */
	public static Bounds bounds(boolean clientSide) {
		return clientSide ? client : server;
	}

	/** 이 엔티티가 벽에 막히는지 (참가자, 관전 아님, 같은 차원). 막히면 그 벽, 아니면 null. */
	private static Bounds boundsFor(Entity entity) {
		if (!(entity instanceof Player player) || player.isSpectator() || !Relations.isPlaying(player)) {
			return null;
		}
		Bounds b = bounds(entity.level().isClientSide());
		if (b == null || !b.dimension().equals(entity.level().dimension().identifier().toString())) {
			return null;
		}
		return b;
	}

	/**
	 * 움직임 충돌 계산에 넣을 보이지 않는 벽. 범위 안에 있을 때만 (밖에 있으면 갇히지 않게 벽을 만들지 않고,
	 * 서버가 돌려보낸다). searchBox(이번 움직임이 지나갈 범위)가 범위 밖으로 걸치는 쪽마다 단단한 판 하나.
	 */
	public static List<VoxelShape> walls(Entity entity, AABB searchBox) {
		Bounds b = boundsFor(entity);
		if (b == null || !b.contains(entity.getBoundingBox())) {
			return List.of();
		}
		List<VoxelShape> walls = new ArrayList<>(2);
		double y0 = Math.max(b.floorY() - 1.0, searchBox.minY - 1.0);
		double y1 = searchBox.maxY + 1.0;
		if (searchBox.minX < b.minX()) {
			walls.add(Shapes.create(b.minX() - 1.0, y0, b.minZ() - 1.0, b.minX(), y1, b.maxZ() + 1.0));
		}
		if (searchBox.maxX > b.maxX()) {
			walls.add(Shapes.create(b.maxX(), y0, b.minZ() - 1.0, b.maxX() + 1.0, y1, b.maxZ() + 1.0));
		}
		if (searchBox.minZ < b.minZ()) {
			walls.add(Shapes.create(b.minX() - 1.0, y0, b.minZ() - 1.0, b.maxX() + 1.0, y1, b.minZ()));
		}
		if (searchBox.maxZ > b.maxZ()) {
			walls.add(Shapes.create(b.minX() - 1.0, y0, b.maxZ(), b.maxX() + 1.0, y1, b.maxZ() + 1.0));
		}
		if (searchBox.minY < b.floorY()) {
			walls.add(Shapes.create(b.minX(), b.floorY() - 1.0, b.minZ(), b.maxX(), b.floorY(), b.maxZ()));
		}
		return walls;
	}

	/** 이 플레이어가 box 자리에 가면 범위 밖으로 나가는지 (돌진, 순간이동 도착 자리 검사). */
	public static boolean blocks(Player player, AABB box) {
		Bounds b = boundsFor(player);
		return b != null && b.contains(player.getBoundingBox()) && !b.contains(box);
	}

	/** 서버 확인: 게임 중에 범위 밖에 있는 참가자는 가장 가까운 부활 지점으로 돌려보낸다. */
	private static void tick(MinecraftServer mcServer) {
		Bounds b = server;
		if (b == null || !Match.isRunning()) {
			return;
		}
		ServerLevel level = FfaArenas.arenaLevel(mcServer);
		if (level == null) {
			return;
		}
		for (ServerPlayer player : MatchModes.onlineParticipants(mcServer)) {
			if (player.isSpectator() || !player.isAlive()) {
				continue;
			}
			boolean otherDimension = player.level() != level;
			if (otherDimension || !b.contains(player.getBoundingBox().deflate(0.05))) {
				FfaPoint spawn = FfaArenas.nearest(mcServer, FfaPoint.Kind.SPAWN, player.blockPosition());
				if (spawn == null) {
					continue;
				}
				Vec3 to = FfaSpots.standPos(level, spawn.pos());
				ForcedMoves.interrupt(player); // 위치를 바꾸는 효과: 하던 일이 끊긴다
				player.teleportTo(level, to.x, to.y, to.z, Set.of(), player.getYRot(), player.getXRot(), true);
				player.setDeltaMovement(Vec3.ZERO);
				player.needsSync = true;
				player.resetFallDistance();
			}
		}
	}

}

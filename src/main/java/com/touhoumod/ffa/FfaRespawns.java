package com.touhoumod.ffa;

import com.touhoumod.match.MatchModes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 개인전 부활 위치 고르기 ({@code respawn/Respawns}가 부름).
 * <ol>
 *   <li>근처({@link FfaConfig#RESPAWN_SAFE_DISTANCE}블록 안)에 적이 없는 부활 지점 가운데 거점에 가장 가까운
 *       {@link FfaConfig#RESPAWN_NEAREST_CHOICES}곳에서 무작위.</li>
 *   <li>그런 곳이 없으면 가장 가까운 적이 가장 먼 부활 지점.</li>
 * </ol>
 * 적 = 살아 있는 다른 참가자 (관전 제외).
 */
public final class FfaRespawns {
	/** 고른 위치 (실제로 설 높이). */
	public record Choice(ServerLevel level, Vec3 pos) {
	}

	private FfaRespawns() {
	}

	/** 개인전이 아니거나 부활 지점이 없으면 null. */
	public static Choice choose(MinecraftServer server, ServerPlayer player) {
		if (!MatchModes.isFfa()) {
			return null;
		}
		ServerLevel level = FfaArenas.arenaLevel(server);
		List<FfaPoint> spawns = FfaArenas.points(server, FfaPoint.Kind.SPAWN);
		if (level == null || spawns.isEmpty()) {
			return null;
		}
		List<Vec3> enemies = new ArrayList<>();
		for (ServerPlayer other : MatchModes.onlineParticipants(server)) {
			if (other != player && other.isAlive() && !other.isSpectator() && other.level() == level) {
				enemies.add(other.position());
			}
		}
		List<BlockPos> zones = FfaArenas.points(server, FfaPoint.Kind.ZONE).stream().map(FfaPoint::pos).toList();
		double safe = FfaConfig.RESPAWN_SAFE_DISTANCE;
		List<FfaPoint> safeSpawns = new ArrayList<>();
		for (FfaPoint spawn : spawns) {
			if (nearestEnemy(spawn.pos(), enemies) > safe) {
				safeSpawns.add(spawn);
			}
		}
		FfaPoint chosen;
		if (!safeSpawns.isEmpty()) {
			safeSpawns.sort(Comparator.comparingDouble(s -> nearestZone(s.pos(), zones)));
			int choices = Math.min(FfaConfig.RESPAWN_NEAREST_CHOICES, safeSpawns.size());
			chosen = safeSpawns.get(ThreadLocalRandom.current().nextInt(choices));
		} else {
			chosen = spawns.stream().max(Comparator.comparingDouble(s -> nearestEnemy(s.pos(), enemies)))
					.orElse(spawns.get(0));
		}
		return new Choice(level, FfaSpots.standPos(level, chosen.pos()));
	}

	private static double nearestEnemy(BlockPos spawn, List<Vec3> enemies) {
		Vec3 at = Vec3.atBottomCenterOf(spawn);
		double best = Double.MAX_VALUE;
		for (Vec3 e : enemies) {
			best = Math.min(best, e.distanceTo(at));
		}
		return best;
	}

	private static double nearestZone(BlockPos spawn, List<BlockPos> zones) {
		double best = Double.MAX_VALUE;
		for (BlockPos z : zones) {
			best = Math.min(best, Math.sqrt(z.distSqr(spawn)));
		}
		return best;
	}
}

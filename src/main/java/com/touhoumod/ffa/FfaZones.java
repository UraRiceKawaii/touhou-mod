package com.touhoumod.ffa;

import com.touhoumod.effect.HiddenBodies;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.match.MatchModes;
import com.touhoumod.network.FfaStatePayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 개인전 거점 (점령 없음). 매 틱 거점마다 안에 있는 참가자를 센다.
 * <ul>
 *   <li>안에 있음 = 거점 가운데에서 가로 {@link FfaConfig#ZONE_RADIUS}블록 안, 높이
 *       ({@link FfaConfig#ZONE_OCCUPY_BELOW} ~ {@link FfaConfig#ZONE_OCCUPY_ABOVE}) 안, 그리고 거점 가운데에서 보이는
 *       곳 (벽 너머, 다른 층은 빠짐).</li>
 *   <li>혼자: {@link FfaConfig#ZONE_POINT_SECONDS}초마다 점수 ({@link FfaScores#onAloneInZone}).
 *       여럿이면 아무도 못 얻고 시간이 멈춘다. 거점에서 나가면 시간이 처음부터.</li>
 *   <li>궁극기 게이지(거점 안이면 더 빨리)와 경험치(혼자일 때만)는 {@link #isInZone}, {@link #isAlone}으로 본다.</li>
 * </ul>
 * 상황(거점 상태, 순위)은 {@link FfaConfig#SYNC_INTERVAL_TICKS}마다 모두에게 보낸다 ({@link FfaStatePayload}).
 */
public final class FfaZones {
	private static final Set<UUID> IN_ZONE = new HashSet<>();
	private static final Set<UUID> ALONE = new HashSet<>();
	private static List<FfaStatePayload.Zone> zones = List.of();
	private static boolean sentActive;

	private FfaZones() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(FfaZones::tick);
		MatchEvents.ENDED.register((server, winner, forced) -> clear(server));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			IN_ZONE.clear();
			ALONE.clear();
			zones = List.of();
			sentActive = false;
		});
	}

	/** 거점 안에 있는지 (개인전 게임 중). */
	public static boolean isInZone(ServerPlayer player) {
		return IN_ZONE.contains(player.getUUID());
	}

	/** 거점에 혼자 있는지 (개인전 게임 중). */
	public static boolean isAlone(ServerPlayer player) {
		return ALONE.contains(player.getUUID());
	}

	/** 개인전 거점의 바닥 가운데 블록 (천리안 대상). 개인전이 아니거나 다른 차원이면 빈 목록. */
	public static List<BlockPos> centers(Level level) {
		MinecraftServer server = level.getServer();
		if (server == null || !MatchModes.isFfa() || FfaArenas.arenaLevel(server) != level) {
			return List.of();
		}
		List<BlockPos> list = new ArrayList<>();
		for (FfaPoint p : FfaArenas.points(server, FfaPoint.Kind.ZONE)) {
			list.add(p.pos().below());
		}
		return list;
	}

	// ===================== 매 틱 =====================

	private static void tick(MinecraftServer server) {
		if (!FfaScores.active()) {
			return;
		}
		ServerLevel level = FfaArenas.arenaLevel(server);
		List<ServerPlayer> players = new ArrayList<>();
		for (ServerPlayer p : MatchModes.onlineParticipants(server)) {
			if (p.isAlive() && !p.isSpectator() && p.level() == level && !HiddenBodies.untargetable(p)) {
				players.add(p);
			}
		}
		Set<UUID> inZone = new HashSet<>();
		Set<UUID> alone = new HashSet<>();
		List<FfaStatePayload.Zone> states = new ArrayList<>();
		List<FfaPoint> points = level == null ? List.of() : FfaArenas.points(server, FfaPoint.Kind.ZONE);
		for (int i = 0; i < points.size(); i++) {
			FfaPoint zone = points.get(i);
			List<ServerPlayer> inside = new ArrayList<>();
			for (ServerPlayer p : players) {
				if (inside(level, zone.pos(), p)) {
					inside.add(p);
					inZone.add(p.getUUID());
				}
			}
			int state = inside.isEmpty() ? FfaStatePayload.EMPTY
					: inside.size() == 1 ? FfaStatePayload.ALONE : FfaStatePayload.CONTESTED;
			UUID holder = state == FfaStatePayload.ALONE ? inside.get(0).getUUID() : null;
			if (holder != null) {
				alone.add(holder);
			}
			states.add(new FfaStatePayload.Zone(FfaPoint.label(FfaPoint.Kind.ZONE, i), zone.pos(), state, holder, 0f));
		}
		for (ServerPlayer p : MatchModes.onlineParticipants(server)) {
			if (alone.contains(p.getUUID())) {
				FfaScores.onAloneInZone(p);
			} else if (!inZone.contains(p.getUUID())) {
				FfaScores.onZoneReset(p); // 나감: 처음부터 (여럿이 있는 동안은 그대로 멈춤)
			}
		}
		IN_ZONE.clear();
		IN_ZONE.addAll(inZone);
		ALONE.clear();
		ALONE.addAll(alone);
		// 혼자 있는 사람의 진행률 (점수를 준 뒤 값)
		List<FfaStatePayload.Zone> withProgress = new ArrayList<>(states.size());
		for (FfaStatePayload.Zone z : states) {
			float progress = z.holder() == null ? 0f : (float) FfaScores.zoneProgress(z.holder());
			withProgress.add(new FfaStatePayload.Zone(z.label(), z.pos(), z.state(), z.holder(), progress));
		}
		boolean changed = !sameStates(zones, withProgress);
		zones = List.copyOf(withProgress);
		if (changed || server.getTickCount() % FfaConfig.SYNC_INTERVAL_TICKS == 0) {
			broadcast(server);
		}
	}

	private static boolean sameStates(List<FfaStatePayload.Zone> a, List<FfaStatePayload.Zone> b) {
		if (a.size() != b.size()) {
			return false;
		}
		for (int i = 0; i < a.size(); i++) {
			if (a.get(i).state() != b.get(i).state() || !a.get(i).pos().equals(b.get(i).pos())) {
				return false;
			}
		}
		return true;
	}

	/** 이 플레이어가 거점 안에 있는지 (가로 거리, 높이, 거점 가운데에서 보이는지). */
	static boolean inside(Level level, BlockPos zone, ServerPlayer player) {
		double cx = zone.getX() + 0.5;
		double cz = zone.getZ() + 0.5;
		double dx = player.getX() - cx;
		double dz = player.getZ() - cz;
		double r = FfaConfig.ZONE_RADIUS + 0.5;
		if (dx * dx + dz * dz > r * r) {
			return false;
		}
		double dy = player.getY() - zone.getY();
		if (dy < -FfaConfig.ZONE_OCCUPY_BELOW || dy > FfaConfig.ZONE_OCCUPY_ABOVE) {
			return false;
		}
		// 거점 가운데 (낮은 곳, 높은 곳)에서 몸통이나 눈이 하나라도 보이면 안에 있는 것
		Vec3[] from = {new Vec3(cx, zone.getY() + 1.2, cz), new Vec3(cx, zone.getY() + 2.6, cz)};
		Vec3[] to = {player.position().add(0.0, 0.9, 0.0), player.getEyePosition()};
		for (Vec3 f : from) {
			for (Vec3 t : to) {
				HitResult hit = level.clip(new ClipContext(f, t, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
						player));
				if (hit.getType() == HitResult.Type.MISS) {
					return true;
				}
			}
		}
		return false;
	}

	// ===================== 알림 =====================

	/** 거점 상태와 순위를 모두에게 보낸다. */
	public static void broadcast(MinecraftServer server) {
		FfaStatePayload payload = payload();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (ServerPlayNetworking.canSend(p, FfaStatePayload.TYPE)) {
				ServerPlayNetworking.send(p, payload);
			}
		}
		sentActive = true;
	}

	private static FfaStatePayload payload() {
		List<FfaStatePayload.Player> players = new ArrayList<>();
		for (FfaScores.Stats s : FfaScores.ranked()) {
			players.add(new FfaStatePayload.Player(s.id(), s.name(), s.score(), s.kills(), s.deaths(),
					FfaScores.rank(s.id()), FfaScores.isLeader(s.id())));
		}
		return new FfaStatePayload(true, zones, List.copyOf(players));
	}

	private static void clear(MinecraftServer server) {
		IN_ZONE.clear();
		ALONE.clear();
		zones = List.of();
		if (sentActive) {
			sentActive = false;
			for (ServerPlayer p : server.getPlayerList().getPlayers()) {
				if (ServerPlayNetworking.canSend(p, FfaStatePayload.TYPE)) {
					ServerPlayNetworking.send(p, FfaStatePayload.INACTIVE);
				}
			}
		}
	}
}

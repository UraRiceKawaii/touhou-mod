package com.touhoumod.ffa;

import com.touhoumod.match.Match;
import com.touhoumod.match.MatchModes;
import com.touhoumod.network.FfaArenaPayload;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 개인전 맵 범위, 거점, 부활 지점의 저장과 읽기, 진행 단계, 클라이언트 알림. 다른 코드는 이 클래스로 배치를 다룬다.
 *
 * <ul>
 *   <li>범위: 두 꼭짓점 ({@link #setCorner}). 범위가 바뀌면 검토 중이던 자동 생성 결과는 지운다.</li>
 *   <li>거점 / 부활 지점: 직접 설치({@code manual})와 자동 생성. 번호는 종류마다 들어간 순서
 *       ({@link FfaPoint#label}).</li>
 *   <li>단계 ({@link Stage}): 준비 → 생성 중 → 검토 중 → 시작 카운트다운 → (게임) → 준비.</li>
 * </ul>
 */
public final class FfaArenas {
	/** 진행 단계. 순서가 클라이언트로 보내는 값이다. */
	public enum Stage {
		/** 범위와 직접 설치. */
		SETUP,
		/** 자동 생성 중 ({@link FfaGenerator}). */
		GENERATING,
		/** 생성이 끝나 관리자 검토 중 (승인 전에는 시작할 수 없다). */
		REVIEW,
		/** 승인 후 시작 카운트다운 ({@link FfaReview}). */
		COUNTDOWN,
		/** 개인전 게임 중. */
		RUNNING
	}

	/** 관리자 아이템 우클릭으로 다음에 찍을 꼭짓점 (OP마다). */
	private static final Map<UUID, Integer> NEXT_CORNER = new HashMap<>();

	private FfaArenas() {
	}

	public static void register() {
		ServerPlayerEvents.JOIN.register(FfaArenas::syncTo);
		ServerPlayerEvents.LEAVE.register(player -> forget(player.getUUID()));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			NEXT_CORNER.clear();
			LAST_SENT.clear();
		});
		// 관리자 권한이 바뀌거나 단계가 바뀌는 것(게임 시작/끝)을 놓치지 않게 가끔 다시 보낸다 (같으면 안 보냄)
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 0) {
				syncAll(server);
			}
		});
	}

	static FfaArenaData data(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(FfaArenaData.TYPE);
	}

	// ===================== 읽기 =====================

	/** 지금 단계. */
	public static Stage stage(MinecraftServer server) {
		if (Match.isRunning() && MatchModes.isFfa()) {
			return Stage.RUNNING;
		}
		if (FfaReview.countingDown()) {
			return Stage.COUNTDOWN;
		}
		if (FfaGenerator.running()) {
			return Stage.GENERATING;
		}
		return data(server).review ? Stage.REVIEW : Stage.SETUP;
	}

	/** 범위 (두 꼭짓점이 같은 차원에 모두 있을 때). */
	public static Optional<FfaArena> arena(MinecraftServer server) {
		FfaArenaData d = data(server);
		if (d.pos1 == null || d.pos2 == null || !d.pos1.dimension().equals(d.pos2.dimension())) {
			return Optional.empty();
		}
		return Optional.of(new FfaArena(d.pos1.dimension(), d.pos1.pos(), d.pos2.pos()));
	}

	/** 범위의 월드 (없으면 null). */
	public static ServerLevel arenaLevel(MinecraftServer server) {
		return arena(server).map(a -> server.getLevel(a.dimension())).orElse(null);
	}

	/** 이 종류의 거점 / 부활 지점 (번호 순서). */
	public static List<FfaPoint> points(MinecraftServer server, FfaPoint.Kind kind) {
		List<FfaPoint> list = new ArrayList<>();
		for (FfaPoint p : data(server).points) {
			if (p.kind() == kind) {
				list.add(p);
			}
		}
		return list;
	}

	/** 모든 거점과 부활 지점 (거점 먼저, 각자 번호 순서). */
	public static List<FfaPoint> allPoints(MinecraftServer server) {
		List<FfaPoint> list = new ArrayList<>(points(server, FfaPoint.Kind.ZONE));
		list.addAll(points(server, FfaPoint.Kind.SPAWN));
		return list;
	}

	/** 번호 (A, 3 …). */
	public static String label(MinecraftServer server, FfaPoint point) {
		return FfaPoint.label(point.kind(), points(server, point.kind()).indexOf(point));
	}

	/** 번호로 찾기 (대소문자 무시). 없으면 null. */
	public static FfaPoint find(MinecraftServer server, String label) {
		for (FfaPoint p : allPoints(server)) {
			if (label(server, p).equalsIgnoreCase(label)) {
				return p;
			}
		}
		return null;
	}

	/** 사람 수에 필요한 거점 수 (3~4명 1개, 5~6명 2개, 7~8명 3개). */
	public static int requiredZones(int players) {
		return players <= 4 ? 1 : players <= 6 ? 2 : 3;
	}

	/** 사람 수에 필요한 부활 지점 수 (사람 × {@link FfaConfig#SPAWNS_PER_PLAYER}, 최소 {@link FfaConfig#MIN_SPAWNS}). */
	public static int requiredSpawns(int players) {
		return Math.max(FfaConfig.MIN_SPAWNS, players * FfaConfig.SPAWNS_PER_PLAYER);
	}

	/** 생성, 승인에 쓰는 사람 수: 접속 중인 참가자 (최소 인원보다 적으면 최소 인원). */
	public static int plannedPlayers(MinecraftServer server) {
		return Math.max(FfaConfig.MIN_PLAYERS, MatchModes.onlineParticipants(server).size());
	}

	/** 관리자(OP)인지. */
	public static boolean isAdmin(Player player) {
		return Commands.LEVEL_GAMEMASTERS.check(player.permissions());
	}

	// ===================== 바꾸기 =====================

	/**
	 * 꼭짓점을 찍는다. which = 1 또는 2, 0이면 이 OP가 다음에 찍을 차례 (1 → 2 → 1 …).
	 *
	 * @return 찍은 꼭짓점 번호 (1 또는 2)
	 */
	public static int setCorner(ServerPlayer player, BlockPos pos, int which) {
		MinecraftServer server = player.level().getServer();
		int corner = which != 0 ? which : NEXT_CORNER.getOrDefault(player.getUUID(), 1);
		GlobalPos global = GlobalPos.of(player.level().dimension(), pos.immutable());
		edit(server, d -> {
			if (corner == 1) {
				d.pos1 = global;
			} else {
				d.pos2 = global;
			}
			dropReview(d); // 범위가 바뀌면 자동 생성 결과는 맞지 않는다
		});
		NEXT_CORNER.put(player.getUUID(), corner == 1 ? 2 : 1);
		return corner;
	}

	/** 거점 / 부활 지점을 더한다 (끝에 붙어서 번호가 가장 크다). */
	public static FfaPoint add(MinecraftServer server, FfaPoint.Kind kind, BlockPos pos, boolean manual) {
		FfaPoint point = new FfaPoint(kind, pos.immutable(), manual);
		edit(server, d -> d.points.add(point));
		return point;
	}

	/** 지운다. */
	public static void remove(MinecraftServer server, FfaPoint point) {
		edit(server, d -> d.points.remove(point));
	}

	/** 자리를 바꾼다 (번호는 그대로). */
	public static FfaPoint replace(MinecraftServer server, FfaPoint point, BlockPos pos, boolean manual) {
		FfaPoint moved = point.withPos(pos, manual);
		edit(server, d -> {
			int i = d.points.indexOf(point);
			if (i >= 0) {
				d.points.set(i, moved);
			}
		});
		return moved;
	}

	/** 가장 가까운 이 종류 (같은 차원 기준은 범위 차원). 없으면 null. */
	public static FfaPoint nearest(MinecraftServer server, FfaPoint.Kind kind, BlockPos from) {
		FfaPoint best = null;
		double bestSqr = Double.MAX_VALUE;
		for (FfaPoint p : points(server, kind)) {
			double sqr = p.pos().distSqr(from);
			if (sqr < bestSqr) {
				bestSqr = sqr;
				best = p;
			}
		}
		return best;
	}

	/** 자동 생성 결과를 지우고 검토를 끝낸다 (직접 설치는 남김). */
	public static void clearGenerated(MinecraftServer server) {
		edit(server, FfaArenas::dropReview);
	}

	/** 검토 시작 (생성이 끝났을 때, 배치를 불러왔을 때). */
	static void beginReview(MinecraftServer server) {
		edit(server, d -> d.review = true);
	}

	/** 자동 생성된 것을 모두 지우고 새로 넣는다 (생성 결과). */
	static void setGenerated(MinecraftServer server, List<FfaPoint> generated, Set<FfaPoint> removedManual) {
		edit(server, d -> {
			d.points.removeIf(p -> !p.manual() || removedManual.contains(p));
			d.points.addAll(generated);
		});
	}

	private static void dropReview(FfaArenaData d) {
		d.points.removeIf(p -> !p.manual());
		d.review = false;
	}

	// ===================== 저장한 배치 =====================

	public static List<String> layoutNames(MinecraftServer server) {
		return List.copyOf(data(server).layouts.keySet());
	}

	/** 지금 범위와 배치를 이름 붙여 저장한다 (같은 이름이면 덮어씀). */
	public static void saveLayout(MinecraftServer server, String name) {
		edit(server, d -> d.layouts.put(name, new FfaArenaData.Layout(Optional.ofNullable(d.pos1),
				Optional.ofNullable(d.pos2), List.copyOf(d.points))));
	}

	/** 저장한 배치를 불러온다. 없으면 false. 불러오면 거점과 부활 지점이 모두 있을 때 바로 검토 상태가 된다. */
	public static boolean loadLayout(MinecraftServer server, String name) {
		FfaArenaData.Layout layout = data(server).layouts.get(name);
		if (layout == null) {
			return false;
		}
		edit(server, d -> {
			d.pos1 = layout.pos1().orElse(null);
			d.pos2 = layout.pos2().orElse(null);
			d.points.clear();
			d.points.addAll(layout.points());
			d.review = layout.points().stream().anyMatch(p -> p.kind() == FfaPoint.Kind.ZONE)
					&& layout.points().stream().anyMatch(p -> p.kind() == FfaPoint.Kind.SPAWN);
		});
		return true;
	}

	// ===================== 알림 =====================

	private static void edit(MinecraftServer server, Consumer<FfaArenaData> change) {
		FfaArenaData d = data(server);
		change.accept(d);
		d.setDirty();
		syncAll(server);
	}

	private static final Map<UUID, FfaArenaPayload> LAST_SENT = new HashMap<>();

	/** 모든 접속자에게 지금 배치를 보낸다 (바뀐 사람에게만). 경계벽 상태도 함께 갱신한다. */
	public static void syncAll(MinecraftServer server) {
		FfaWalls.update(server);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			syncTo(player);
		}
	}

	private static void syncTo(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		if (!ServerPlayNetworking.canSend(player, FfaArenaPayload.TYPE)) {
			return;
		}
		FfaArenaPayload payload = payload(server, isAdmin(player));
		if (payload.equals(LAST_SENT.get(player.getUUID()))) {
			return;
		}
		LAST_SENT.put(player.getUUID(), payload);
		ServerPlayNetworking.send(player, payload);
	}

	private static FfaArenaPayload payload(MinecraftServer server, boolean admin) {
		Optional<FfaArena> arena = arena(server);
		List<FfaArenaPayload.Point> points = new ArrayList<>();
		for (FfaPoint.Kind kind : FfaPoint.Kind.values()) {
			List<FfaPoint> list = points(server, kind);
			for (int i = 0; i < list.size(); i++) {
				FfaPoint p = list.get(i);
				points.add(new FfaArenaPayload.Point(kind == FfaPoint.Kind.ZONE, FfaPoint.label(kind, i), p.pos(),
						p.manual()));
			}
		}
		return new FfaArenaPayload(arena.isPresent(),
				arena.map(a -> a.dimension().identifier().toString()).orElse(""),
				arena.map(FfaArena::minX).orElse(0), arena.map(FfaArena::maxX).orElse(0),
				arena.map(FfaArena::minZ).orElse(0), arena.map(FfaArena::maxZ).orElse(0),
				arena.map(FfaArena::floorY).orElse(0), stage(server).ordinal(), FfaWalls.active(false), admin,
				List.copyOf(points));
	}

	/** 접속이 끊긴 사람의 마지막 보낸 값 지우기. */
	static void forget(UUID id) {
		LAST_SENT.remove(id);
	}
}

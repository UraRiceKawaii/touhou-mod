package com.touhoumod.ffa;

import com.touhoumod.ffa.FfaPlanner.Pt;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * {@code /touhou ffa generate}: 범위 안에 거점과 부활 지점을 자동으로 배치한다. 서버가 멈추지 않게 여러 틱에 나눠
 * 진행하고, 진행률을 실행한 관리자의 액션바에 보여 준다.
 *
 * <ol>
 *   <li>살펴보기: 범위의 모든 세로줄에서 디딜 수 있는 자리를 찾는다 ({@link FfaSpots#standable}). 실내, 여러 층 포함.</li>
 *   <li>잇기: 걸어서 이어진 가장 큰 공간만 남긴다 ({@link FfaPlanner#mainArea}).</li>
 *   <li>거점 후보: 원 안이 충분히 넓은 자리 ({@link FfaPlanner#coverage}).</li>
 *   <li>배치: 직접 설치를 먼저 쓰고 (거점이 너무 많으면 무작위로 지움), 모자라는 만큼 고르게 채운다.</li>
 * </ol>
 * 끝나면 검토 상태가 된다 ({@link FfaReview}). 마지막 결과는 기억해 두어 {@code reroll}이 다시 살펴보지 않고 쓴다.
 */
public final class FfaGenerator {
	private enum Phase {
		SCAN, CONNECT, ZONES, PLACE
	}

	/** 진행 중인 생성. */
	private static final class Job {
		final UUID initiator;
		final FfaArena arena;
		final ServerLevel level;
		final Random random = new Random();
		Phase phase = Phase.SCAN;
		int column;
		final Set<Long> cells = new HashSet<>();
		Set<Long> area = Set.of();
		/** 잇기 계산 (서버 틱을 막지 않게 다른 스레드에서). */
		CompletableFuture<Set<Long>> connecting;
		List<Pt> zoneSample = List.of();
		int zoneIndex;
		final List<Pt> zoneCandidates = new ArrayList<>();

		Job(UUID initiator, FfaArena arena, ServerLevel level) {
			this.initiator = initiator;
			this.arena = arena;
			this.level = level;
		}

		int columns() {
			return arena.width() * arena.depth();
		}
	}

	/** 마지막 생성에서 찾은 공간 (reroll용). */
	private record Result(FfaArena arena, Set<Long> area, List<Pt> zoneCandidates) {
	}

	private static Job job;
	private static Result last;

	private FfaGenerator() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(FfaGenerator::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			job = null;
			last = null;
		});
	}

	public static boolean running() {
		return job != null;
	}

	/** 생성을 시작한다. 시작할 수 없으면 그 이유. */
	public static Component start(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		if (job != null) {
			return Component.translatable("message.touhoumod.ffa.gen.already");
		}
		FfaArena arena = FfaArenas.arena(server).orElse(null);
		if (arena == null) {
			return Component.translatable("message.touhoumod.ffa.warn.no_arena");
		}
		ServerLevel level = server.getLevel(arena.dimension());
		if (level == null) {
			return Component.translatable("message.touhoumod.ffa.warn.no_arena");
		}
		if (arena.width() > FfaConfig.MAX_ARENA_SIZE || arena.depth() > FfaConfig.MAX_ARENA_SIZE) {
			return Component.translatable("message.touhoumod.ffa.gen.too_big", FfaConfig.MAX_ARENA_SIZE);
		}
		FfaArenas.clearGenerated(server); // 이전 자동 결과는 지우고 다시
		job = new Job(player.getUUID(), arena, level);
		FfaArenas.syncAll(server);
		return null;
	}

	/** 진행 중인 생성을 멈춘다. 멈췄으면 true. */
	public static boolean cancel(MinecraftServer server) {
		if (job == null) {
			return false;
		}
		job = null;
		FfaArenas.syncAll(server);
		return true;
	}

	// ===================== 매 틱 =====================

	private static void tick(MinecraftServer server) {
		Job j = job;
		if (j == null) {
			return;
		}
		// 도중에 범위가 바뀌면 그만둔다
		if (!FfaArenas.arena(server).map(j.arena::equals).orElse(false)) {
			job = null;
			tell(server, j, Component.translatable("message.touhoumod.ffa.gen.aborted").withStyle(ChatFormatting.RED));
			FfaArenas.syncAll(server);
			return;
		}
		switch (j.phase) {
			case SCAN -> scan(j);
			case CONNECT -> {
				if (j.connecting == null) {
					Set<Long> cells = j.cells;
					j.connecting = CompletableFuture.supplyAsync(() -> FfaPlanner.mainArea(cells));
				}
				if (!j.connecting.isDone()) {
					break;
				}
				j.area = j.connecting.join();
				if (j.area.isEmpty()) {
					job = null;
					tell(server, j, Component.translatable("message.touhoumod.ffa.gen.no_space")
							.withStyle(ChatFormatting.RED));
					FfaArenas.syncAll(server);
					return;
				}
				List<Pt> sample = new ArrayList<>();
				for (Pt p : FfaPlanner.sample(j.area, FfaConfig.ZONE_CANDIDATES * 3, j.random)) {
					if (FfaPlanner.edgeDistance(p, j.arena.minX(), j.arena.maxX(), j.arena.minZ(), j.arena.maxZ())
							>= FfaConfig.ZONE_RADIUS) {
						sample.add(p);
						if (sample.size() >= FfaConfig.ZONE_CANDIDATES) {
							break;
						}
					}
				}
				j.zoneSample = sample;
				j.phase = Phase.ZONES;
			}
			case ZONES -> {
				int end = Math.min(j.zoneSample.size(), j.zoneIndex + FfaConfig.ZONE_CANDIDATES_PER_TICK);
				for (; j.zoneIndex < end; j.zoneIndex++) {
					Pt p = j.zoneSample.get(j.zoneIndex);
					if (FfaPlanner.coverage(j.area, p, FfaConfig.ZONE_RADIUS, FfaConfig.ZONE_HEIGHT_BAND)
							>= FfaConfig.ZONE_MIN_COVERAGE) {
						j.zoneCandidates.add(p);
					}
				}
				if (j.zoneIndex >= j.zoneSample.size()) {
					j.phase = Phase.PLACE;
				}
			}
			case PLACE -> {
				job = null;
				last = new Result(j.arena, j.area, List.copyOf(j.zoneCandidates));
				place(server, j.initiator, true);
				return;
			}
		}
		if (server.getTickCount() % 5 == 0) {
			ServerPlayer player = server.getPlayerList().getPlayer(j.initiator);
			if (player != null) {
				player.sendOverlayMessage(progress(j));
			}
		}
	}

	private static void scan(Job j) {
		FfaArena a = j.arena;
		int budget = FfaConfig.SCAN_BLOCKS_PER_TICK;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int total = j.columns();
		int floor = Math.max(a.floorY() + 1, j.level.getMinY() + 1);
		while (budget > 0 && j.column < total) {
			int x = a.minX() + j.column % a.width();
			int z = a.minZ() + j.column / a.width();
			int top = Math.min(j.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), j.level.getMaxY() - 1);
			for (int y = floor; y <= top; y++) {
				pos.set(x, y, z);
				if (FfaSpots.standable(j.level, pos)) {
					j.cells.add(FfaPlanner.key(x, y, z));
				}
			}
			budget -= Math.max(1, top - floor + 1);
			j.column++;
		}
		if (j.column >= total) {
			j.phase = Phase.CONNECT;
		}
	}

	private static Component progress(Job j) {
		int percent = switch (j.phase) {
			case SCAN -> j.column * 80 / Math.max(1, j.columns());
			case CONNECT -> 80;
			case ZONES -> 82 + j.zoneIndex * 17 / Math.max(1, j.zoneSample.size());
			case PLACE -> 99;
		};
		return Component.translatable("message.touhoumod.ffa.gen.progress",
				Component.translatable("message.touhoumod.ffa.gen.phase." + j.phase.name().toLowerCase()), percent)
				.withStyle(ChatFormatting.YELLOW);
	}

	// ===================== 배치 =====================

	/**
	 * 마지막으로 찾은 공간으로 자동 위치를 (다시) 고른다. 직접 설치는 그대로 쓴다.
	 *
	 * @param fresh 생성 직후인지 (거점이 너무 많을 때 직접 설치를 지우는 것은 이때만)
	 */
	private static void place(MinecraftServer server, UUID initiator, boolean fresh) {
		Result r = last;
		Random random = new Random();
		int players = FfaArenas.plannedPlayers(server);
		int needZones = FfaArenas.requiredZones(players);
		int needSpawns = FfaArenas.requiredSpawns(players);

		List<FfaPoint> manualZones = new ArrayList<>(FfaArenas.points(server, FfaPoint.Kind.ZONE).stream()
				.filter(FfaPoint::manual).toList());
		Set<FfaPoint> removed = new HashSet<>();
		if (fresh && manualZones.size() > needZones) {
			List<FfaPoint> shuffled = new ArrayList<>(manualZones);
			Collections.shuffle(shuffled, random);
			removed.addAll(shuffled.subList(needZones, shuffled.size()));
			manualZones.removeAll(removed);
		}
		List<Pt> zones = new ArrayList<>(manualZones.stream().map(p -> pt(p.pos())).toList());
		List<Pt> newZones = FfaPlanner.pickZones(r.zoneCandidates(), zones, Math.max(0, needZones - zones.size()),
				FfaConfig.ZONE_MIN_DISTANCE, r.arena().minX(), r.arena().maxX(), r.arena().minZ(), r.arena().maxZ(),
				random);
		zones.addAll(newZones);

		List<FfaPoint> manualSpawns = FfaArenas.points(server, FfaPoint.Kind.SPAWN).stream()
				.filter(FfaPoint::manual).toList();
		List<Pt> newSpawns = FfaPlanner.pickSpawns(spawnCandidates(r, zones, random),
				manualSpawns.stream().map(p -> pt(p.pos())).toList(),
				Math.max(0, needSpawns - manualSpawns.size()), random);

		List<FfaPoint> generated = new ArrayList<>();
		newZones.forEach(p -> generated.add(new FfaPoint(FfaPoint.Kind.ZONE, pos(p), false)));
		newSpawns.forEach(p -> generated.add(new FfaPoint(FfaPoint.Kind.SPAWN, pos(p), false)));
		FfaArenas.setGenerated(server, generated, removed);
		FfaArenas.beginReview(server);

		ServerPlayer player = server.getPlayerList().getPlayer(initiator);
		List<Component> report = new ArrayList<>();
		report.add(Component.translatable("message.touhoumod.ffa.gen.done", players,
				zones.size(), needZones, manualZones.size(),
				manualSpawns.size() + newSpawns.size(), needSpawns, manualSpawns.size()).withStyle(ChatFormatting.GREEN));
		if (!removed.isEmpty()) {
			report.add(Component.translatable("message.touhoumod.ffa.gen.removed_manual", removed.size())
					.withStyle(ChatFormatting.GOLD));
		}
		if (zones.size() < needZones) {
			report.add(Component.translatable("message.touhoumod.ffa.gen.short_zones", needZones - zones.size())
					.withStyle(ChatFormatting.RED));
		}
		if (manualSpawns.size() + newSpawns.size() < needSpawns) {
			report.add(Component.translatable("message.touhoumod.ffa.gen.short_spawns",
					needSpawns - manualSpawns.size() - newSpawns.size()).withStyle(ChatFormatting.RED));
		}
		report.add(Component.translatable("message.touhoumod.ffa.next.review").withStyle(ChatFormatting.AQUA));
		if (player != null) {
			report.forEach(player::sendSystemMessage);
			player.sendOverlayMessage(Component.translatable("message.touhoumod.ffa.gen.finished")
					.withStyle(ChatFormatting.GREEN));
			if (fresh) {
				FfaAdminItems.giveCheckItems(player);
			}
		}
	}

	private static List<Pt> spawnCandidates(Result r, List<Pt> zones, Random random) {
		List<Pt> candidates = new ArrayList<>();
		double keepOut = FfaConfig.ZONE_RADIUS + FfaConfig.SPAWN_ZONE_MARGIN;
		for (Pt p : FfaPlanner.sample(r.area(), FfaConfig.SPAWN_CANDIDATES, random)) {
			if (FfaPlanner.edgeDistance(p, r.arena().minX(), r.arena().maxX(), r.arena().minZ(), r.arena().maxZ())
					< FfaConfig.EDGE_MARGIN) {
				continue;
			}
			boolean inZone = false;
			for (Pt z : zones) {
				if (p.horizontalDistance(z) < keepOut && Math.abs(p.y() - z.y()) <= 6) {
					inZone = true;
					break;
				}
			}
			if (!inZone) {
				candidates.add(p);
			}
		}
		return candidates;
	}

	/**
	 * 자동 위치를 다시 고른다 (직접 설치한 것은 그대로).
	 *
	 * @param point 하나만 다시 고를 때 그 위치, 모두면 null
	 * @return 문제가 있으면 그 이유, 다시 골랐으면 null
	 */
	public static Component reroll(ServerPlayer player, FfaPoint point) {
		MinecraftServer server = player.level().getServer();
		Result r = last;
		if (r == null || !FfaArenas.arena(server).map(r.arena()::equals).orElse(false)) {
			return Component.translatable("message.touhoumod.ffa.reroll.no_data");
		}
		if (point == null) {
			place(server, player.getUUID(), false);
			return null;
		}
		if (point.manual()) {
			return Component.translatable("message.touhoumod.ffa.reroll.manual");
		}
		Random random = new Random();
		List<Pt> zones = new ArrayList<>(FfaArenas.points(server, FfaPoint.Kind.ZONE).stream()
				.filter(p -> !p.equals(point)).map(p -> pt(p.pos())).toList());
		List<Pt> picked;
		if (point.kind() == FfaPoint.Kind.ZONE) {
			List<Pt> candidates = r.zoneCandidates().stream()
					.filter(c -> c.horizontalDistance(pt(point.pos())) > 4.0).toList();
			picked = FfaPlanner.pickZones(candidates, zones, 1, FfaConfig.ZONE_MIN_DISTANCE, r.arena().minX(),
					r.arena().maxX(), r.arena().minZ(), r.arena().maxZ(), random);
		} else {
			List<Pt> others = FfaArenas.points(server, FfaPoint.Kind.SPAWN).stream()
					.filter(p -> !p.equals(point)).map(p -> pt(p.pos())).toList();
			List<Pt> candidates = spawnCandidates(r, zones, random).stream()
					.filter(c -> c.horizontalDistance(pt(point.pos())) > 4.0).toList();
			picked = FfaPlanner.pickSpawns(candidates, others, 1, random);
		}
		if (picked.isEmpty()) {
			return Component.translatable("message.touhoumod.ffa.reroll.none");
		}
		FfaArenas.replace(server, point, pos(picked.get(0)), false);
		return null;
	}

	private static Pt pt(BlockPos pos) {
		return new Pt(pos.getX(), pos.getY(), pos.getZ());
	}

	private static BlockPos pos(Pt p) {
		return new BlockPos(p.x(), p.y(), p.z());
	}

	private static void tell(MinecraftServer server, Job j, Component message) {
		ServerPlayer player = server.getPlayerList().getPlayer(j.initiator);
		if (player != null) {
			player.sendSystemMessage(message);
		}
	}
}

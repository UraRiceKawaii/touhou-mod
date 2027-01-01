package com.touhoumod.ffa;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.match.Match;
import com.touhoumod.skill.DashManager;
import com.touhoumod.skill.SkillCasts;
import com.touhoumod.match.MatchConfig;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.match.MatchModes;
import com.touhoumod.race.Race;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 개인전 배치 검토, 승인, 시작 카운트다운, 시작과 끝 처리.
 *
 * <ul>
 *   <li>승인({@link #approve}): 검토 중일 때만. 지금 인원에 맞는 거점 수와 다르거나 부활 지점이 모자라면 먼저 경고하고,
 *       한 번 더 승인하면 그대로 시작한다. 승인하면 관리자 아이템을 회수하고 {@link FfaConfig#COUNTDOWN_SECONDS}초
 *       카운트다운 후 게임을 시작한다. 개인전은 이렇게만 시작할 수 있다.</li>
 *   <li>시작하면 참가자를 서로 다른 부활 지점(서로 멀리)으로 보낸다.</li>
 *   <li>끝나면 자동 생성 결과를 지운다 (경계와 거점 표시가 사라짐). 직접 설치한 위치는 남는다.</li>
 * </ul>
 */
public final class FfaReview {
	/** 경고 후 다시 승인하면 그대로 시작하는 시간 (틱). */
	private static final int CONFIRM_TICKS = 30 * 20;

	private static int countdownTicks;
	/** 경고 후 다시 승인을 기다리는 동안 (서버 틱 번호, 이때까지). */
	private static int confirmUntil = -1;
	private static boolean starting;

	private FfaReview() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(FfaReview::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			countdownTicks = 0;
			confirmUntil = -1;
			starting = false;
		});
		MatchEvents.STARTED.register(server -> {
			if (MatchModes.isFfa()) {
				placePlayers(server);
			}
		});
		MatchEvents.ENDED.register((server, winner, forced) -> {
			if (MatchModes.isFfa()) {
				FfaArenas.clearGenerated(server);
			}
		});
	}

	public static boolean countingDown() {
		return countdownTicks > 0;
	}

	/** 승인 후 카운트다운이 끝나 게임을 시작하는 중인지 (이때만 개인전을 시작할 수 있다). */
	public static boolean isStarting() {
		return starting;
	}

	// ===================== 승인 =====================

	/** 승인. 시작할 수 없거나 경고가 있으면 알리고 false. */
	public static boolean approve(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		if (FfaArenas.stage(server) != FfaArenas.Stage.REVIEW) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.approve.not_review")
					.withStyle(ChatFormatting.RED));
			return false;
		}
		List<Component> problems = new ArrayList<>(baseProblems(server));
		if (!problems.isEmpty()) {
			problems.forEach(p -> player.sendSystemMessage(p.copy().withStyle(ChatFormatting.RED)));
			return false;
		}
		int players = MatchModes.onlineParticipants(server).size();
		List<Component> warnings = new ArrayList<>();
		int zones = FfaArenas.points(server, FfaPoint.Kind.ZONE).size();
		int needZones = FfaArenas.requiredZones(players);
		if (zones != needZones) {
			warnings.add(Component.translatable("message.touhoumod.ffa.approve.zone_count", players, needZones, zones));
		}
		int spawns = FfaArenas.points(server, FfaPoint.Kind.SPAWN).size();
		int needSpawns = FfaArenas.requiredSpawns(players);
		if (spawns < needSpawns) {
			warnings.add(Component.translatable("message.touhoumod.ffa.approve.spawn_count", players, needSpawns,
					spawns));
		}
		if (!warnings.isEmpty() && server.getTickCount() > confirmUntil) {
			warnings.forEach(w -> player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.warn", w)
					.withStyle(ChatFormatting.GOLD)));
			player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.approve.confirm",
					CONFIRM_TICKS / 20).withStyle(ChatFormatting.YELLOW));
			confirmUntil = server.getTickCount() + CONFIRM_TICKS;
			return false;
		}
		confirmUntil = -1;
		countdownTicks = FfaConfig.COUNTDOWN_SECONDS * 20;
		FfaAdminItems.collect(server);
		server.getPlayerList().broadcastSystemMessage(Component.translatable("message.touhoumod.ffa.approve.started",
				player.getDisplayName(), FfaConfig.COUNTDOWN_SECONDS).withStyle(ChatFormatting.GREEN), false);
		FfaArenas.syncAll(server);
		return true;
	}

	/** 승인과 시작을 막는 문제 (참가 인원, 거점/부활 지점 없음). */
	private static List<Component> baseProblems(MinecraftServer server) {
		List<Component> problems = new ArrayList<>();
		if (Race.isRunning()) {
			problems.add(Component.translatable("message.touhoumod.race.blocks_match"));
		}
		int players = MatchModes.onlineParticipants(server).size();
		if (players < FfaConfig.MIN_PLAYERS) {
			problems.add(Component.translatable("message.touhoumod.ffa.not_enough", players, FfaConfig.MIN_PLAYERS));
		}
		if (players > FfaConfig.MAX_PLAYERS) {
			problems.add(Component.translatable("message.touhoumod.ffa.too_many", players, FfaConfig.MAX_PLAYERS));
		}
		if (FfaArenas.arenaLevel(server) == null) {
			problems.add(Component.translatable("message.touhoumod.ffa.warn.no_arena"));
		}
		problems.addAll(FfaGame.characterProblems(server));
		if (FfaArenas.points(server, FfaPoint.Kind.ZONE).isEmpty()) {
			problems.add(Component.translatable("message.touhoumod.ffa.approve.no_zone"));
		}
		if (FfaArenas.points(server, FfaPoint.Kind.SPAWN).isEmpty()) {
			problems.add(Component.translatable("message.touhoumod.ffa.approve.no_spawn"));
		}
		return problems;
	}

	/**
	 * 취소: 생성 중이면 멈추고, 카운트다운 중이면 검토로 돌아가고, 검토 중이면 자동 생성 결과를 지운다
	 * (직접 설치는 남음). 관리자 아이템을 회수한다.
	 */
	public static void cancel(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		FfaArenas.Stage stage = FfaArenas.stage(server);
		String key;
		switch (stage) {
			case GENERATING -> {
				FfaGenerator.cancel(server);
				key = "message.touhoumod.ffa.cancel.generating";
			}
			case COUNTDOWN -> {
				countdownTicks = 0;
				key = "message.touhoumod.ffa.cancel.countdown";
			}
			case REVIEW -> {
				FfaArenas.clearGenerated(server);
				key = "message.touhoumod.ffa.cancel.review";
			}
			default -> {
				player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.cancel.nothing")
						.withStyle(ChatFormatting.GRAY));
				return;
			}
		}
		FfaAdminItems.collect(server);
		server.getPlayerList().broadcastSystemMessage(Component.translatable(key, player.getDisplayName())
				.withStyle(ChatFormatting.YELLOW), false);
		FfaArenas.syncAll(server);
	}

	// ===================== 카운트다운 =====================

	private static void tick(MinecraftServer server) {
		if (countdownTicks <= 0) {
			return;
		}
		if (!MatchModes.isFfa() || Match.isRunning()) {
			countdownTicks = 0;
			FfaArenas.syncAll(server);
			return;
		}
		List<Component> problems = baseProblems(server);
		if (!problems.isEmpty()) {
			countdownTicks = 0;
			broadcast(server, Component.translatable("message.touhoumod.ffa.countdown_aborted")
					.withStyle(ChatFormatting.RED));
			problems.forEach(p -> broadcast(server, p));
			FfaArenas.syncAll(server);
			return;
		}
		if (countdownTicks % 20 == 0) {
			int seconds = countdownTicks / 20;
			for (ServerPlayer p : server.getPlayerList().getPlayers()) {
				p.connection.send(new ClientboundSetTitlesAnimationPacket(0, 25, 5));
				p.connection.send(new ClientboundSetSubtitleTextPacket(
						Component.translatable("message.touhoumod.ffa.countdown_sub")));
				p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(Integer.toString(seconds))
						.withStyle(seconds <= 3 ? ChatFormatting.RED : ChatFormatting.GOLD)));
				if (seconds <= 5) {
					MatchConfig.WARNING_SOUND.playTo(p);
				}
			}
		}
		countdownTicks--;
		if (countdownTicks > 0) {
			return;
		}
		starting = true;
		List<Component> startProblems;
		try {
			startProblems = Match.start(server);
		} finally {
			starting = false;
		}
		if (!startProblems.isEmpty()) {
			broadcast(server, Component.translatable("message.touhoumod.ffa.countdown_aborted")
					.withStyle(ChatFormatting.RED));
			startProblems.forEach(p -> broadcast(server, p));
		}
		FfaArenas.syncAll(server);
	}

	private static void broadcast(MinecraftServer server, Component message) {
		server.getPlayerList().broadcastSystemMessage(message, false);
	}

	// ===================== 시작 =====================

	/** 참가자를 서로 다른 부활 지점으로 보낸다 (고른 지점끼리 서로 최대한 멀게). */
	private static void placePlayers(MinecraftServer server) {
		ServerLevel level = FfaArenas.arenaLevel(server);
		List<FfaPoint> spawns = new ArrayList<>(FfaArenas.points(server, FfaPoint.Kind.SPAWN));
		List<ServerPlayer> players = new ArrayList<>(MatchModes.onlineParticipants(server));
		if (level == null || spawns.isEmpty()) {
			return;
		}
		Random random = new Random();
		Collections.shuffle(players, random);
		Collections.shuffle(spawns, random);
		List<BlockPos> chosen = new ArrayList<>();
		for (ServerPlayer player : players) {
			BlockPos best = null;
			double bestScore = -1.0;
			for (FfaPoint spawn : spawns) {
				if (chosen.contains(spawn.pos()) && chosen.size() < spawns.size()) {
					continue;
				}
				double near = Double.MAX_VALUE;
				for (BlockPos c : chosen) {
					near = Math.min(near, Math.sqrt(c.distSqr(spawn.pos())));
				}
				if (near > bestScore) {
					bestScore = near;
					best = spawn.pos();
				}
			}
			if (best == null) {
				best = spawns.get(random.nextInt(spawns.size())).pos();
			}
			chosen.add(best);
			DashManager.stop(player);
			SkillCasts.cancelCharge(player);
			SkillCasts.interruptChannel(player);
			ModEffects.clearAll(player);
			player.stopRiding();
			player.setHealth(player.getMaxHealth());
			Vec3 to = FfaSpots.standPos(level, best);
			player.teleportTo(level, to.x, to.y, to.z, Set.of(), player.getYRot(), player.getXRot(), true);
			player.setDeltaMovement(Vec3.ZERO);
			player.resetFallDistance();
		}
	}
}

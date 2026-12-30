package com.touhoumod.ffa;

import com.touhoumod.ultimate.UltimateGauge;
import com.touhoumod.match.Match;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.match.MatchModes;
import com.touhoumod.team.Relations;
import com.touhoumod.util.Ticks;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 개인전 점수 ({@link FfaConfig}의 수치).
 *
 * <ul>
 *   <li>킬 {@link FfaConfig#KILL_POINTS}점. 잡힌 사람이 현재 1등(점수 {@link FfaConfig#LEADER_MIN_SCORE} 이상, 공동 포함)이면
 *       {@link FfaConfig#LEADER_BONUS_POINTS}점 더. 킬은 기존 킬 경험치와 같은 판정 ({@code level.CombatCredit}).</li>
 *   <li>거점 원 안에 혼자 {@link FfaConfig#ZONE_POINT_SECONDS}초 있을 때마다 {@link FfaConfig#ZONE_POINTS}점
 *       ({@link #onAloneInZone}, 나가거나 혼자가 아니게 되면 {@link #onZoneReset}).</li>
 *   <li>{@link FfaConfig#WIN_SCORE}점을 먼저 얻으면 그 틱이 끝날 때 게임이 끝난다 ({@link #winReached}).</li>
 *   <li>순위: 점수 → 킬 수 → 준 데미지. 모두 같으면 같은 순위 (1등이 여럿이면 공동 우승).</li>
 * </ul>
 * 게임이 시작될 때 지우고, 끝난 뒤에도 다음 게임 전까지 남겨 둔다 (결과 화면용).
 */
public final class FfaScores {
	/** 한 사람의 기록. */
	public static final class Stats {
		private final UUID id;
		private String name;
		private int score;
		private int kills;
		private int deaths;
		private double damage;
		/** 거점에 혼자 있은 시간 (틱, 점수를 줄 때마다 0부터). */
		private int zoneTicks;

		private Stats(UUID id, String name) {
			this.id = id;
			this.name = name;
		}

		public UUID id() {
			return id;
		}

		public String name() {
			return name;
		}

		public int score() {
			return score;
		}

		public int kills() {
			return kills;
		}

		public int deaths() {
			return deaths;
		}

		public double damage() {
			return damage;
		}
	}

	/** 순위 비교: 점수 → 킬 수 → 준 데미지 (높은 쪽이 앞). */
	public static final Comparator<Stats> RANKING = Comparator.comparingInt(Stats::score).reversed()
			.thenComparing(Comparator.comparingInt(Stats::kills).reversed())
			.thenComparing(Comparator.comparingDouble(Stats::damage).reversed());

	private static final Map<UUID, Stats> STATS = new HashMap<>();
	private static boolean winReached;

	private FfaScores() {
	}

	public static void register() {
		MatchEvents.STARTED.register(FfaScores::onStarted);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			STATS.clear();
			winReached = false;
		});
	}

	/** 지금 개인전 게임 중인지 (점수가 쌓이는지). */
	public static boolean active() {
		return Match.isRunning() && MatchModes.isFfa();
	}

	private static void onStarted(MinecraftServer server) {
		STATS.clear();
		winReached = false;
		if (!MatchModes.isFfa()) {
			return;
		}
		for (ServerPlayer player : MatchModes.onlineParticipants(server)) {
			stats(player);
		}
	}

	// ===================== 점수 쌓기 =====================

	/** 킬 (CombatCredit 판정). 1등 보너스는 점수를 주기 전 순위로 본다. */
	public static void onKill(ServerPlayer killer, ServerPlayer victim) {
		if (!active() || !Relations.isEnemy(killer, victim)) {
			return;
		}
		boolean leader = isLeader(victim.getUUID());
		int points = FfaConfig.KILL_POINTS + (leader ? FfaConfig.LEADER_BONUS_POINTS : 0);
		Stats stats = stats(killer);
		stats.kills++;
		add(stats, points);
		killer.sendOverlayMessage(Component.translatable(leader ? "message.touhoumod.ffa.kill_leader" : "message.touhoumod.ffa.kill",
				points, victim.getDisplayName()).withStyle(leader ? ChatFormatting.GOLD : ChatFormatting.YELLOW));
	}

	/** 데스 (점수는 깎이지 않고 횟수만). */
	public static void onDeath(ServerPlayer victim) {
		if (active() && Relations.isPlaying(victim)) {
			stats(victim).deaths++;
		}
	}

	/** 적에게 실제로 들어간 데미지 (동점일 때 비교). */
	public static void onDamageDealt(ServerPlayer attacker, ServerPlayer victim, float amount) {
		if (active() && amount > 0f && Relations.isEnemy(attacker, victim)) {
			stats(attacker).damage += amount;
			UltimateGauge.add(attacker, amount * FfaConfig.ULT_PER_DAMAGE);
		}
	}

	/** 거점 원 안에 혼자 있는 한 틱. {@link FfaConfig#ZONE_POINT_SECONDS}초가 찰 때마다 점수. */
	public static void onAloneInZone(ServerPlayer player) {
		if (!active() || !Relations.isPlaying(player)) {
			return;
		}
		Stats stats = stats(player);
		stats.zoneTicks++;
		if (stats.zoneTicks >= Ticks.fromSecondsAtLeastOne(FfaConfig.ZONE_POINT_SECONDS)) {
			stats.zoneTicks = 0;
			add(stats, FfaConfig.ZONE_POINTS);
		}
	}

	/** 거점에서 나감 (죽음 포함): 다음 점수까지 시간이 처음부터. 여럿이 있는 동안은 부르지 않는다 (시간이 멈춤). */
	public static void onZoneReset(ServerPlayer player) {
		Stats stats = STATS.get(player.getUUID());
		if (stats != null) {
			stats.zoneTicks = 0;
		}
	}

	/** 다음 거점 점수까지 지난 비율 (0~1, 화면 표시용). */
	public static double zoneProgress(UUID id) {
		Stats stats = STATS.get(id);
		return stats == null ? 0.0 : stats.zoneTicks / (double) Ticks.fromSecondsAtLeastOne(FfaConfig.ZONE_POINT_SECONDS);
	}

	private static void add(Stats stats, int points) {
		stats.score += points;
		if (stats.score >= FfaConfig.WIN_SCORE) {
			winReached = true;
		}
	}

	private static Stats stats(ServerPlayer player) {
		Stats stats = STATS.computeIfAbsent(player.getUUID(), id -> new Stats(id, player.getScoreboardName()));
		stats.name = player.getScoreboardName();
		return stats;
	}

	// ===================== 읽기 =====================

	/** 누군가 {@link FfaConfig#WIN_SCORE}점에 닿았는지 ({@code Match}가 틱 끝에 확인하고 게임을 끝낸다). */
	public static boolean winReached() {
		return winReached;
	}

	/** 이 사람의 기록 (없으면 null). */
	public static Stats get(UUID id) {
		return STATS.get(id);
	}

	/** 현재 1등인지: 점수가 {@link FfaConfig#LEADER_MIN_SCORE} 이상이고 가장 높음 (공동 포함). */
	public static boolean isLeader(UUID id) {
		Stats stats = STATS.get(id);
		return stats != null && stats.score >= FfaConfig.LEADER_MIN_SCORE && stats.score == topScore();
	}

	/** 가장 높은 점수 (참가자 기준, 없으면 0). */
	public static int topScore() {
		int top = 0;
		for (Stats stats : ranked()) {
			top = Math.max(top, stats.score);
		}
		return top;
	}

	/** 지금 참가자(게임 중에 나간 사람 제외)의 기록을 순위대로. */
	public static List<Stats> ranked() {
		List<Stats> list = new ArrayList<>();
		for (Stats stats : STATS.values()) {
			if (MatchModes.participants().contains(stats.id)) {
				list.add(stats);
			}
		}
		list.sort(RANKING);
		return list;
	}

	/** 순위 (1부터, 점수·킬·데미지가 모두 같으면 같은 순위). 기록이 없으면 0. */
	public static int rank(UUID id) {
		List<Stats> list = ranked();
		for (int i = 0; i < list.size(); i++) {
			if (list.get(i).id.equals(id)) {
				int rank = i;
				while (rank > 0 && RANKING.compare(list.get(rank - 1), list.get(i)) == 0) {
					rank--;
				}
				return rank + 1;
			}
		}
		return 0;
	}

	/** 우승자 (1등, 공동 포함). 기록이 없으면 빈 목록. */
	public static List<Stats> winners() {
		List<Stats> list = ranked();
		List<Stats> winners = new ArrayList<>();
		for (Stats stats : list) {
			if (RANKING.compare(list.get(0), stats) == 0) {
				winners.add(stats);
			}
		}
		return winners;
	}
}

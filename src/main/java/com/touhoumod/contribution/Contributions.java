package com.touhoumod.contribution;

import com.touhoumod.match.MatchModes;
import com.touhoumod.team.Relations;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.PlayerCharacterData;
import com.touhoumod.level.PlayerLevels;
import com.touhoumod.match.Match;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.network.MatchResultPayload;
import com.touhoumod.team.Teams;
import com.touhoumod.team.ZoneTeam;
import com.touhoumod.util.Ticks;
import com.touhoumod.zone.ZoneEvents;
import com.touhoumod.zone.Zones;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 플레이어별 기여도와 킬 / 데스 / 어시스트 수, 게임 결과. 점수는 {@link ContributionConfig}.
 *
 * <ul>
 *   <li>팀이 있는 플레이어만, 게임 중에만 얻는다. 게임이 시작되면 모두 0. 죽어도 그대로이고 깎이지 않는다.</li>
 *   <li>점수를 주는 곳: 킬 / 어시스트 / 데스 수({@code CombatCredit}), 데미지({@code ContributionDamageMixin}),
 *       점령 성공 / 상대 바닥 겹 줄이기 / 점령 끊기({@link ZoneEvents}), 우리 팀 점령지 안에 있기(여기 {@link #tick}).
 *       회복 스킬이 생기면 {@link #onHealed}를 부르면 된다.</li>
 *   <li>게임이 끝나면 결과({@link MatchResultPayload})를 만들어 모두에게 보낸다. 결과는 다음 게임이 시작될 때까지 남아서,
 *       그 사이 접속한 사람에게도 보낸다.</li>
 * </ul>
 * 서버 메모리에만 있고 월드에 저장하지 않는다 (게임 상태처럼). 탭 목록의 실시간 기여도는 {@code PlayerStatusSync}가 보낸다.
 */
public final class Contributions {
	private static final class Stats {
		String name = "";
		ZoneTeam team;
		String character = "";
		int level = 1;
		final double[] points = new double[ContributionSource.values().length];
		int kills;
		int deaths;
		int assists;

		int rounded(ContributionSource source) {
			return (int) Math.round(points[source.ordinal()]);
		}

		/** 합계 = 반올림한 항목의 합 (보이는 내역과 맞춘다). */
		int total() {
			int sum = 0;
			for (ContributionSource source : ContributionSource.values()) {
				sum += rounded(source);
			}
			return sum;
		}
	}

	private static final Map<UUID, Stats> STATS = new LinkedHashMap<>();
	/** 마지막 게임 결과. 결과가 없으면 (다음 게임이 시작되면) null. */
	private static MatchResultPayload lastResult;

	private Contributions() {
	}

	public static void register() {
		MatchEvents.STARTED.register(Contributions::onStarted);
		MatchEvents.ENDED.register((server, winner, forced) -> onEnded(server, winner, forced));
		ServerTickEvents.END_SERVER_TICK.register(Contributions::tick);

		ZoneEvents.CAPTURED.register((level, zone, previous, team, capturers) -> {
			for (ServerPlayer player : capturers) {
				add(player, ContributionSource.CAPTURE, ContributionConfig.CAPTURE);
			}
		});
		ZoneEvents.RINGS_RELEASED.register((level, zone, owner, team, rings, attackers) -> {
			for (ServerPlayer player : attackers) {
				add(player, ContributionSource.CAPTURE, ContributionConfig.ENEMY_RING_REMOVED * rings);
			}
		});
		ZoneEvents.ATTEMPT_BROKEN.register((level, zone, victim, attacker) -> {
			ZoneTeam team = Teams.get(attacker);
			if (team != null && team == zone.owner()) {
				add(attacker, ContributionSource.BREAK, ContributionConfig.BREAK_CAPTURE);
			}
		});

		ServerPlayerEvents.JOIN.register(player -> {
			if (lastResult != null) {
				send(player, lastResult.withFresh(false));
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			STATS.clear();
			lastResult = null;
		});
	}

	// ===================== 읽기 =====================

	/** 지금(게임 중) 또는 마지막 게임의 기여도 합계. 기록이 없으면 0. */
	public static int total(UUID id) {
		Stats stats = STATS.get(id);
		return stats == null ? 0 : stats.total();
	}

	/** 지금 기여도를 얻을 수 있는지 (팀 있음, 게임 중). */
	public static boolean canEarn(ServerPlayer player) {
		return Relations.isPlaying(player) && (Match.isRunning() || !ContributionConfig.ONLY_DURING_MATCH);
	}

	// ===================== 점수 주기 =====================

	/** 기여도를 더한다. 팀이 없거나 게임 중이 아니면 무시. */
	public static void add(ServerPlayer player, ContributionSource source, double points) {
		if (points <= 0.0 || !canEarn(player)) {
			return;
		}
		entry(player).points[source.ordinal()] += points;
	}

	/** 킬 (CombatCredit 판정). */
	public static void onKill(ServerPlayer killer) {
		if (canEarn(killer)) {
			entry(killer).kills++;
			add(killer, ContributionSource.KILL, ContributionConfig.KILL);
		}
	}

	/** 어시스트 (CombatCredit 판정). */
	public static void onAssist(ServerPlayer player) {
		if (canEarn(player)) {
			entry(player).assists++;
			add(player, ContributionSource.ASSIST, ContributionConfig.ASSIST);
		}
	}

	/** 데스 (점수는 깎이지 않고 횟수만 센다). */
	public static void onDeath(ServerPlayer victim) {
		if (canEarn(victim)) {
			entry(victim).deaths++;
		}
	}

	/** 상대 팀 플레이어에게 실제로 들어간 데미지 (줄어든 체력 + 흡수 체력). */
	public static void onDamageDealt(ServerPlayer attacker, ServerPlayer victim, float amount) {
		if (amount > 0f && Relations.isEnemy(attacker, victim)) {
			add(attacker, ContributionSource.DAMAGE, amount * ContributionConfig.DAMAGE_PER_HP);
		}
	}

	/**
	 * 회복 기여도. 회복 스킬이 생기면 실제로 늘어난 체력(최대 체력을 넘는 부분 제외)을 넘겨 부르면 된다.
	 * 자기 자신을 포함해 우리 팀을 회복시켰을 때 센다.
	 */
	public static void onHealed(ServerPlayer healer, LivingEntity target, float amount) {
		if (amount > 0f && Relations.isAlly(healer, target)) { // 자기 자신 포함 아군
			add(healer, ContributionSource.HEAL, amount * ContributionConfig.HEAL_PER_HP);
		}
	}

	// ===================== 게임 진행 =====================

	private static void onStarted(MinecraftServer server) {
		STATS.clear();
		lastResult = null;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (Relations.isPlaying(player)) {
				stats(player);
			}
			send(player, MatchResultPayload.cleared());
		}
	}

	/** 매 틱: 우리 팀 점령지 안에 있기. 1초마다 이름, 팀, 캐릭터, 레벨을 기록해 둔다 (나간 사람의 결과용). */
	private static void tick(MinecraftServer server) {
		boolean refresh = server.getTickCount() % Ticks.PER_SECOND == 0;
		double perTick = ContributionConfig.ZONE_PER_SECOND / Ticks.PER_SECOND;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!canEarn(player)) {
				continue;
			}
			if (Zones.standingInOwnedZone(player)) {
				add(player, ContributionSource.ZONE, perTick);
			}
			if (refresh) {
				stats(player);
			}
		}
	}

	private static void onEnded(MinecraftServer server, ZoneTeam winner, boolean forced) {
		if (MatchModes.isFfa()) {
			return; // 팀전 결과 화면은 팀전에서만 (개인전 결과는 ffa 쪽)
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (Relations.isPlaying(player)) {
				stats(player); // 최종 레벨, 캐릭터, 팀을 기록
			}
		}
		lastResult = buildResult(server, winner, forced);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			send(player, lastResult);
		}
	}

	private static MatchResultPayload buildResult(MinecraftServer server, ZoneTeam winner, boolean forced) {
		List<Map.Entry<UUID, Stats>> ranked = new ArrayList<>();
		for (Map.Entry<UUID, Stats> entry : STATS.entrySet()) {
			if (entry.getValue().team != null) {
				ranked.add(entry);
			}
		}
		// 기여도 → 킬 → 적은 데스 → 이름 순
		ranked.sort(Comparator.<Map.Entry<UUID, Stats>>comparingInt(e -> -e.getValue().total())
				.thenComparingInt(e -> -e.getValue().kills)
				.thenComparingInt(e -> e.getValue().deaths)
				.thenComparing(e -> e.getValue().name, String.CASE_INSENSITIVE_ORDER));

		// 전체 1위 = MVP, 각 팀 1위 = 팀 1위 (0점이면 없음)
		UUID mvp = null;
		Map<ZoneTeam, UUID> teamBest = new EnumMap<>(ZoneTeam.class);
		for (Map.Entry<UUID, Stats> entry : ranked) {
			if (entry.getValue().total() <= 0) {
				break;
			}
			if (mvp == null) {
				mvp = entry.getKey();
			}
			teamBest.putIfAbsent(entry.getValue().team, entry.getKey());
		}

		List<MatchResultPayload.Row> rows = new ArrayList<>();
		for (Map.Entry<UUID, Stats> entry : ranked) {
			UUID id = entry.getKey();
			Stats stats = entry.getValue();
			int[] points = new int[ContributionSource.values().length];
			for (ContributionSource source : ContributionSource.values()) {
				points[source.ordinal()] = stats.rounded(source);
			}
			byte badge = id.equals(mvp) ? MatchResultPayload.BADGE_MVP
					: id.equals(teamBest.get(stats.team)) ? MatchResultPayload.BADGE_TEAM_BEST
					: MatchResultPayload.BADGE_NONE;
			rows.add(new MatchResultPayload.Row(id, stats.name, ZoneTeam.toByte(stats.team), stats.character,
					stats.level, server.getPlayerList().getPlayer(id) != null, stats.kills, stats.deaths,
					stats.assists, points, badge));
		}
		return new MatchResultPayload(true, true, ZoneTeam.toByte(winner), forced,
				(int) Zones.ownedBy(server, ZoneTeam.BLUE), (int) Zones.ownedBy(server, ZoneTeam.RED), List.copyOf(rows));
	}

	// ===================== 채팅 기록 =====================

	/**
	 * 게임 끝 채팅 기록({@code XpLog})에 붙는 한 줄: 기여도 합계, 항목별 점수, 킬 / 데스 / 어시스트.
	 * 기록이 없으면 null.
	 */
	public static Component chatLine(UUID id) {
		Stats stats = STATS.get(id);
		if (stats == null) {
			return null;
		}
		MutableComponent line = Component.literal("  └ ").withStyle(ChatFormatting.DARK_GRAY);
		line.append(Component.translatable("xplog.touhoumod.contribution", stats.total())
				.withStyle(ChatFormatting.GOLD));
		line.append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY));
		boolean first = true;
		for (ContributionSource source : ContributionSource.values()) {
			int value = stats.rounded(source);
			if (value == 0 && !source.shownWhenZero()) {
				continue;
			}
			if (!first) {
				line.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY));
			}
			first = false;
			line.append(Component.translatable(source.translationKey()).withStyle(ChatFormatting.GRAY))
					.append(Component.literal(" " + value)
							.withStyle(value > 0 ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY));
		}
		line.append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY))
				.append(Component.translatable("xplog.touhoumod.kda", stats.kills, stats.deaths, stats.assists)
						.withStyle(ChatFormatting.AQUA));
		return line;
	}

	// ===================== 내부 =====================

	/** 기록을 꺼낸다. 처음이면 만들고 이름, 팀, 캐릭터, 레벨을 채운다 (갱신은 1초마다 {@link #tick}에서). */
	private static Stats entry(ServerPlayer player) {
		Stats stats = STATS.get(player.getUUID());
		return stats != null ? stats : stats(player);
	}

	/** 기록을 꺼내면서 이름, 팀, 캐릭터, 레벨을 지금 값으로 갱신한다 (팀이 없어졌으면 마지막 팀을 유지). */
	private static Stats stats(ServerPlayer player) {
		Stats stats = STATS.computeIfAbsent(player.getUUID(), id -> new Stats());
		stats.name = player.getScoreboardName();
		ZoneTeam team = Teams.get(player);
		if (team != null) {
			stats.team = team;
		}
		CharacterDefinition character = PlayerCharacterData.get(player);
		stats.character = character == null ? "" : character.id().toString();
		stats.level = PlayerLevels.level(player);
		return stats;
	}

	private static void send(ServerPlayer player, MatchResultPayload payload) {
		if (ServerPlayNetworking.canSend(player, MatchResultPayload.TYPE)) {
			ServerPlayNetworking.send(player, payload);
		}
	}
}

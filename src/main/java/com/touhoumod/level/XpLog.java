package com.touhoumod.level;

import com.touhoumod.contribution.Contributions;
import com.touhoumod.match.Match;
import com.touhoumod.match.MatchConfig;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.settings.TouhouSettings;
import com.touhoumod.team.Teams;
import com.touhoumod.team.ZoneTeam;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 테스트용 경험치 기록. 게임을 시작하면 비우고, 게임이 끝나면 플레이어별로 경험치를 어디서 얼마나 얻었는지
 * (서 있기, 점령, 킬, 어시스트, 역전 보너스 합계), 최종 레벨, 만렙 도달 시간을 채팅으로 모두에게 보여 준다.
 * 플레이어마다 아래 줄에 기여도 항목별 합계와 킬 / 데스 / 어시스트도 붙인다 ({@link Contributions#chatLine}).
 * {@code /touhou settings xplog on|off}로 켜고 끈다 (기본 켜짐). 기록 자체는 항상 한다.
 * 캐릭터를 바꿔 레벨이 초기화되어도 합계는 그대로 남는다.
 */
public final class XpLog {
	private static final class Entry {
		String name;
		ZoneTeam team;
		final Map<XpSource, Integer> totals = new EnumMap<>(XpSource.class);
		int discarded;
		/** 만렙에 도달한 게임 경과 틱 (-1 = 못 함). */
		int maxReachedTick = -1;
	}

	private static final Map<UUID, Entry> ENTRIES = new LinkedHashMap<>();

	private XpLog() {
	}

	static void register() {
		MatchEvents.STARTED.register(server -> ENTRIES.clear());
		MatchEvents.ENDED.register((server, winner, forced) -> {
			if (TouhouSettings.get(TouhouSettings.Key.XP_LOG)) {
				print(server);
			}
		});
	}

	private static Entry entry(ServerPlayer player) {
		Entry entry = ENTRIES.computeIfAbsent(player.getUUID(), id -> new Entry());
		entry.name = player.getScoreboardName();
		entry.team = Teams.get(player);
		return entry;
	}

	/** 얻은 경험치 (applied = 실제로 들어간 양, discarded = 만렙이라 버린 양). */
	static void record(ServerPlayer player, XpSource source, int applied, int discarded) {
		Entry entry = entry(player);
		if (applied > 0) {
			entry.totals.merge(source, applied, Integer::sum);
		}
		entry.discarded += Math.max(0, discarded);
	}

	static void reachedMax(ServerPlayer player) {
		Entry entry = entry(player);
		if (entry.maxReachedTick < 0) {
			entry.maxReachedTick = Match.isRunning()
					? MatchConfig.DURATION_SECONDS * 20 - Match.remainingTicks()
					: 0;
		}
	}

	private static void print(MinecraftServer server) {
		// 팀이 있는 접속자는 경험치가 0이어도 보여 준다.
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (Teams.get(player) != null) {
				entry(player);
			}
		}
		List<Map.Entry<UUID, Entry>> rows = new ArrayList<>(ENTRIES.entrySet());
		rows.sort(Comparator.<Map.Entry<UUID, Entry>>comparingInt(e -> e.getValue().team == null ? 99 : e.getValue().team.ordinal())
				.thenComparing(e -> e.getValue().name, String.CASE_INSENSITIVE_ORDER));

		List<Component> lines = new ArrayList<>();
		lines.add(Component.translatable("xplog.touhoumod.header").withStyle(ChatFormatting.GOLD));
		if (rows.isEmpty()) {
			lines.add(Component.translatable("xplog.touhoumod.empty").withStyle(ChatFormatting.GRAY));
		}
		for (Map.Entry<UUID, Entry> row : rows) {
			lines.add(line(server, row.getKey(), row.getValue()));
			Component contribution = Contributions.chatLine(row.getKey());
			if (contribution != null) {
				lines.add(contribution);
			}
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			lines.forEach(player::sendSystemMessage);
		}
	}

	private static Component line(MinecraftServer server, UUID id, Entry entry) {
		ServerPlayer online = server.getPlayerList().getPlayer(id);
		int level = online != null ? PlayerLevels.level(online) : 0;

		MutableComponent name = Component.literal(entry.name);
		name = entry.team == null ? name.withStyle(ChatFormatting.WHITE) : name.withColor(entry.team.nameColor().rgb());

		MutableComponent line = Component.empty().append(name).append(" ");
		if (level > 0) {
			line.append(Component.literal("Lv." + level).withStyle(ChatFormatting.YELLOW));
		} else {
			line.append(Component.translatable("xplog.touhoumod.offline").withStyle(ChatFormatting.DARK_GRAY));
		}
		if (entry.maxReachedTick >= 0) {
			line.append(" ").append(Component.translatable("xplog.touhoumod.max_at", Match.format(entry.maxReachedTick))
					.withStyle(ChatFormatting.GOLD));
		}
		line.append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY));
		int sum = 0;
		boolean first = true;
		for (XpSource source : XpSource.values()) {
			int value = entry.totals.getOrDefault(source, 0);
			sum += value;
			if (!first) {
				line.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY));
			}
			first = false;
			line.append(Component.translatable(source.translationKey()).withStyle(ChatFormatting.GRAY))
					.append(Component.literal(" " + value).withStyle(value > 0 ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY));
		}
		line.append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY))
				.append(Component.translatable("xplog.touhoumod.total", sum).withStyle(ChatFormatting.AQUA));
		if (entry.discarded > 0) {
			line.append(" ").append(Component.translatable("xplog.touhoumod.discarded", entry.discarded)
					.withStyle(ChatFormatting.DARK_GRAY));
		}
		return line;
	}
}

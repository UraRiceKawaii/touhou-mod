package com.touhoumod.ffa;

import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.PlayerCharacterData;
import com.touhoumod.match.MatchModes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.List;

/**
 * 개인전 시작 조건과 결과 알림. 게임 진행(시간, 시작, 끝)은 팀전과 같은 {@code match.Match}가 하고,
 * 개인전일 때 여기를 부른다.
 *
 * <p>개인전은 배치 검토 후 승인해야만 시작한다 ({@link FfaReview#approve}). {@code /touhou match start}로는 시작하지 않는다.
 */
public final class FfaGame {
	/** 채팅 결과에 보여 줄 순위 수. */
	private static final int RESULT_LINES = 8;

	private FfaGame() {
	}

	/** 시작할 수 없는 이유 목록 (시작할 수 있으면 빈 목록). */
	public static List<Component> startProblems(MinecraftServer server) {
		List<Component> problems = new ArrayList<>();
		if (!FfaReview.isStarting()) {
			problems.add(Component.translatable("message.touhoumod.ffa.start_via_approve"));
			return problems;
		}
		int online = MatchModes.onlineParticipants(server).size();
		if (online < FfaConfig.MIN_PLAYERS) {
			problems.add(Component.translatable("message.touhoumod.ffa.not_enough", online, FfaConfig.MIN_PLAYERS));
		}
		if (online > FfaConfig.MAX_PLAYERS) {
			problems.add(Component.translatable("message.touhoumod.ffa.too_many", online, FfaConfig.MAX_PLAYERS));
		}
		problems.addAll(characterProblems(server));
		return problems;
	}

	/** 팀전 전용 캐릭터를 고른 참가자 (개인전을 시작할 수 없다). */
	public static List<Component> characterProblems(MinecraftServer server) {
		List<Component> problems = new ArrayList<>();
		for (ServerPlayer player : MatchModes.onlineParticipants(server)) {
			CharacterDefinition character = PlayerCharacterData.get(player);
			if (character != null && character.teamOnly()) {
				problems.add(Component.translatable("message.touhoumod.ffa.team_only_selected", player.getDisplayName(),
						Component.translatable(character.selectItem().getDescriptionId())));
			}
		}
		return problems;
	}

	/** 결과 제목: "○○ 우승!" 또는 "공동 우승: ○○, △△". 기록이 없으면 무승부. */
	public static Component resultTitle() {
		List<FfaScores.Stats> winners = FfaScores.winners();
		if (winners.isEmpty()) {
			return Component.translatable("message.touhoumod.match.draw").withStyle(ChatFormatting.WHITE);
		}
		if (winners.size() == 1) {
			return Component.translatable("message.touhoumod.ffa.win", winners.get(0).name())
					.withStyle(ChatFormatting.GOLD);
		}
		return Component.translatable("message.touhoumod.ffa.win_shared", names(winners)).withStyle(ChatFormatting.GOLD);
	}

	/** 결과 부제: 1등 점수. */
	public static Component resultSubtitle() {
		List<FfaScores.Stats> winners = FfaScores.winners();
		return winners.isEmpty() ? Component.empty()
				: Component.translatable("message.touhoumod.ffa.win_score", winners.get(0).score());
	}

	/** 채팅에 보여 줄 순위표 (점수, 킬/데스). */
	public static List<Component> resultLines() {
		List<Component> lines = new ArrayList<>();
		List<FfaScores.Stats> ranked = FfaScores.ranked();
		for (int i = 0; i < Math.min(RESULT_LINES, ranked.size()); i++) {
			FfaScores.Stats stats = ranked.get(i);
			lines.add(Component.translatable("message.touhoumod.ffa.result_line", FfaScores.rank(stats.id()),
					stats.name(), stats.score(), stats.kills(), stats.deaths()).withStyle(ChatFormatting.GRAY));
		}
		return lines;
	}

	private static String names(List<FfaScores.Stats> list) {
		StringBuilder sb = new StringBuilder();
		for (FfaScores.Stats stats : list) {
			if (!sb.isEmpty()) {
				sb.append(", ");
			}
			sb.append(stats.name());
		}
		return sb.toString();
	}
}

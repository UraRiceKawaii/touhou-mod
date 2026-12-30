package com.touhoumod.ffa;

import com.touhoumod.match.Match;
import com.touhoumod.match.MatchModes;
import com.touhoumod.match.Spectators;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * 개인전 참가와 나가기 ("개인전 참가" 아이템, /touhou ffa join|leave). 참가자 목록은 월드에 저장된다 ({@link MatchModes}).
 *
 * <ul>
 *   <li>개인전 모드에서만, 게임 중이 아닐 때만 참가할 수 있다. 최대 {@link FfaConfig#MAX_PLAYERS}명.</li>
 *   <li>게임 중에 나가면 바로 관전 모드가 된다 (팀전에서 팀을 나갈 때와 같음). 점수는 남지만 결과에서는 빠진다.</li>
 *   <li>참가하지 않은 사람은 게임이 시작되면 관전 모드가 된다 ({@link Spectators}).</li>
 * </ul>
 */
public final class FfaParticipants {
	private FfaParticipants() {
	}

	/** 참가한다. 참가했으면 true. 못 했으면 본인에게 이유를 알린다. */
	public static boolean join(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		if (!MatchModes.isFfa()) {
			return fail(player, Component.translatable("message.touhoumod.ffa.not_ffa_mode"));
		}
		if (Match.isRunning()) {
			return fail(player, Component.translatable("message.touhoumod.ffa.join_running"));
		}
		if (MatchModes.participants().contains(player.getUUID())) {
			return fail(player, Component.translatable("message.touhoumod.ffa.already_joined"));
		}
		if (MatchModes.participants().size() >= FfaConfig.MAX_PLAYERS) {
			return fail(player, Component.translatable("message.touhoumod.ffa.full", FfaConfig.MAX_PLAYERS));
		}
		MatchModes.editParticipants(server, ids -> ids.add(player.getUUID()));
		server.getPlayerList().broadcastSystemMessage(Component.translatable("message.touhoumod.ffa.joined",
				player.getDisplayName(), MatchModes.participants().size(), FfaConfig.MAX_PLAYERS)
				.withStyle(ChatFormatting.YELLOW), false);
		return true;
	}

	/** 나간다. 나갔으면 true. */
	public static boolean leave(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		if (!MatchModes.participants().contains(player.getUUID())) {
			return fail(player, Component.translatable("message.touhoumod.ffa.not_joined"));
		}
		MatchModes.editParticipants(server, ids -> ids.remove(player.getUUID()));
		server.getPlayerList().broadcastSystemMessage(Component.translatable("message.touhoumod.ffa.left",
				player.getDisplayName(), MatchModes.participants().size(), FfaConfig.MAX_PLAYERS)
				.withStyle(ChatFormatting.GRAY), false);
		Spectators.onLeftTeam(player); // 게임 중에 나가면 바로 관전 모드
		return true;
	}

	private static boolean fail(ServerPlayer player, Component reason) {
		player.sendSystemMessage(reason.copy().withStyle(ChatFormatting.RED));
		return false;
	}
}

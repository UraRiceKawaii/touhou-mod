package com.touhoumod.match;

import com.touhoumod.network.MatchModePayload;
import com.touhoumod.team.Teams;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 게임 방식(팀전 / 개인전)과 개인전 참가자. 월드에 저장되고, 바뀌면 모든 접속자에게 알린다 ({@link MatchModePayload}).
 * 적, 아군 판정은 {@code team.Relations}로, 참가자 관리는 {@code ffa.FfaParticipants}로 한다.
 *
 * <ul>
 *   <li>게임 중에는 바꿀 수 없다.</li>
 *   <li>개인전으로 바꾸면 모두 팀전 팀에서 빠진다 (같은 팀이 남아 있으면 바닐라 평타가 막히므로).</li>
 *   <li>팀전으로 바꾸면 개인전 참가자 목록이 비워진다.</li>
 * </ul>
 */
public final class MatchModes {
	private static MatchModeData data;

	private MatchModes() {
	}

	public static void register() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			data = server.overworld().getDataStorage().computeIfAbsent(MatchModeData.TYPE);
			ModeState.setServer(data.state());
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			data = null;
			ModeState.setServer(ModeState.DEFAULT);
		});
		ServerPlayerEvents.JOIN.register(MatchModes::syncTo);
	}

	/** 지금 게임 방식 (서버). */
	public static MatchMode mode() {
		return ModeState.of(false).mode();
	}

	/** 지금 개인전 방식인지 (서버). */
	public static boolean isFfa() {
		return mode() == MatchMode.FFA;
	}

	/** 개인전 참가자 (접속하지 않은 사람 포함). */
	public static Set<UUID> participants() {
		return ModeState.of(false).participants();
	}

	/** 접속해 있는 개인전 참가자. */
	public static List<ServerPlayer> onlineParticipants(MinecraftServer server) {
		List<ServerPlayer> players = new ArrayList<>();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (participants().contains(player.getUUID())) {
				players.add(player);
			}
		}
		return players;
	}

	/**
	 * 게임 방식을 바꾼다. 바꿨으면 null, 못 바꿨으면 그 이유. 같은 방식이면 아무것도 하지 않는다.
	 */
	public static Component setMode(MinecraftServer server, MatchMode mode) {
		if (Match.isRunning()) {
			return Component.translatable("message.touhoumod.mode.running");
		}
		if (mode() == mode) {
			return Component.translatable("message.touhoumod.mode.already", mode.displayName());
		}
		if (mode == MatchMode.FFA) {
			Teams.clearAll(server); // 같은 팀끼리 막히는 바닐라 평타 등이 남지 않게
		}
		MatchModeData d = data(server);
		d.mode = mode;
		d.participants.clear();
		save(server, d);
		Component announce = Component.translatable("message.touhoumod.mode.changed", mode.displayName())
				.withStyle(ChatFormatting.GOLD);
		server.getPlayerList().broadcastSystemMessage(announce, false);
		return null;
	}

	/** 개인전 참가자 목록을 바꾸고 모두에게 알린다 ({@code ffa.FfaParticipants}). */
	public static void editParticipants(MinecraftServer server, Consumer<Set<UUID>> change) {
		MatchModeData d = data(server);
		change.accept(d.participants);
		save(server, d);
	}

	private static void save(MinecraftServer server, MatchModeData d) {
		d.setDirty();
		ModeState.setServer(d.state());
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			syncTo(player);
		}
	}

	private static MatchModeData data(MinecraftServer server) {
		if (data == null) {
			data = server.overworld().getDataStorage().computeIfAbsent(MatchModeData.TYPE);
		}
		return data;
	}

	private static void syncTo(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, MatchModePayload.TYPE)) {
			ModeState state = ModeState.of(false);
			ServerPlayNetworking.send(player, new MatchModePayload(state.mode(), List.copyOf(state.participants())));
		}
	}

}

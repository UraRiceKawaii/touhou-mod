package com.touhoumod.match;

import com.touhoumod.ffa.FfaConfig;
import com.touhoumod.ffa.FfaGame;
import com.touhoumod.ffa.FfaScores;
import com.touhoumod.network.MatchSyncPayload;
import com.touhoumod.race.Race;
import com.touhoumod.respawn.Respawns;
import com.touhoumod.team.ZoneTeam;
import com.touhoumod.zone.CaptureZone;
import com.touhoumod.zone.Zones;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 점령전 게임 진행: 시작, 남은 시간, 끝과 승패.
 *
 * <ul>
 *   <li>시작 ({@link #start}): 모든 팀의 부활 포인트가 있어야 시작한다. 모든 점령지를 중립으로 초기화하고,
 *       팀이 있는 플레이어를 자기 팀 부활 포인트로 보낸 뒤 {@link MatchConfig#DURATION_SECONDS}초를 센다.</li>
 *   <li>끝: 시간이 다 되면 점령지를 더 많이 차지한 팀이 이긴다. 같으면 팀 색으로 바뀐 바닥 겹 수 합계,
 *       그것도 같으면 무승부.</li>
 *   <li>게임 중이 아닐 때는 점령 시도, 바닥 확장이 멈춘다 ({@link MatchConfig#CAPTURE_ONLY_DURING_MATCH}).</li>
 * </ul>
 * <b>개인전</b>({@link MatchModes#isFfa()}): 접속 중인 참가자가 {@code ffa.FfaConfig}의 인원 범위여야 시작하고,
 * 정해진 시간이 지나거나 누군가 목표 점수에 닿으면 끝난다. 점수, 순위, 결과 문장은 {@code ffa} 패키지가 정한다.
 * 다른 코드는 {@link #isRunning()}, {@link #remainingTicks()}, {@link MatchEvents}를 쓰면 된다.
 * 게임 상태는 저장하지 않는다 (서버를 끄면 게임도 끝난다).
 */
public final class Match {
	private static boolean running;
	private static int remainingTicks;
	/** 이번 게임 전체 시간 (틱, 방식마다 다름). */
	private static int durationTicks;

	private Match() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(Match::tick);
		ServerPlayerEvents.JOIN.register(Match::syncTo);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			running = false;
			remainingTicks = 0;
		});
	}

	/** 게임 중인지. */
	public static boolean isRunning() {
		return running;
	}

	/** 남은 시간 (틱). 게임 중이 아니면 0. */
	public static int remainingTicks() {
		return running ? remainingTicks : 0;
	}

	/** 이번 게임이 시작된 뒤 지난 시간 (틱). 게임 중이 아니면 0. */
	public static int elapsedTicks() {
		return running ? durationTicks - remainingTicks : 0;
	}

	/** 점령 시도, 바닥 확장이 진행되어도 되는지. */
	public static boolean allowsCapture() {
		return running || !MatchConfig.CAPTURE_ONLY_DURING_MATCH;
	}

	/**
	 * 게임을 시작한다. 시작했으면 빈 목록, 시작하지 못했으면 그 이유(채팅에 보여 줄 문장) 목록.
	 * 이미 게임 중이거나, 부활 포인트가 설치되지 않은 팀이 있으면 시작하지 않는다.
	 * 시작하면 팀이 있는 플레이어는 모두 자기 팀 부활 포인트로 이동한다 ({@link Respawns}, {@link MatchEvents#STARTED}).
	 */
	public static List<Component> start(MinecraftServer server) {
		if (running) {
			return List.of(Component.translatable("message.touhoumod.match.already_running"));
		}
		if (Race.isRunning()) {
			return List.of(Component.translatable("message.touhoumod.race.blocks_match"));
		}
		boolean ffa = MatchModes.isFfa();
		List<Component> problems = new ArrayList<>();
		if (ffa) {
			problems.addAll(FfaGame.startProblems(server));
		}
		for (ZoneTeam team : ffa ? new ZoneTeam[0] : ZoneTeam.values()) {
			if (!Respawns.hasSpawnPoint(server, team)) {
				problems.add(Component.translatable("message.touhoumod.match.no_spawn_point", team.displayName()));
			}
		}
		if (!problems.isEmpty()) {
			return problems;
		}
		if (!ffa && MatchConfig.RESET_ZONES_ON_START) {
			Zones.resetAll(server);
		}
		running = true;
		durationTicks = (ffa ? FfaConfig.DURATION_SECONDS : MatchConfig.DURATION_SECONDS) * 20;
		remainingTicks = durationTicks;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			title(player, Component.translatable("message.touhoumod.match.start").withStyle(ChatFormatting.GOLD),
					Component.translatable("message.touhoumod.match.start_sub", format(remainingTicks)));
			MatchConfig.START_SOUND.playTo(player);
		}
		syncAll(server);
		MatchEvents.STARTED.invoker().onStarted(server);
		return List.of();
	}

	/** 게임을 강제로 멈춘다 (승패 없음). 게임 중이 아니면 false. */
	public static boolean stop(MinecraftServer server) {
		if (!running) {
			return false;
		}
		running = false;
		remainingTicks = 0;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			title(player, Component.translatable("message.touhoumod.match.stopped").withStyle(ChatFormatting.GRAY),
					Component.empty());
		}
		syncAll(server);
		MatchEvents.ENDED.invoker().onEnded(server, null, true);
		return true;
	}

	private static void tick(MinecraftServer server) {
		if (!running) {
			return;
		}
		remainingTicks--;
		if (remainingTicks > 0 && remainingTicks % 20 == 0 && remainingTicks <= MatchConfig.WARNING_SECONDS * 20) {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				MatchConfig.WARNING_SOUND.playTo(player);
			}
		}
		if (remainingTicks <= 0) {
			finish(server);
			return;
		}
		if (MatchModes.isFfa() && FfaScores.winReached()) {
			finish(server); // 개인전: 목표 점수에 닿으면 바로 끝
			return;
		}
		if (remainingTicks % MatchConfig.SYNC_INTERVAL_TICKS == 0) {
			syncAll(server);
		}
	}

	private static void finish(MinecraftServer server) {
		running = false;
		remainingTicks = 0;
		boolean ffa = MatchModes.isFfa();
		ZoneTeam winner = ffa ? null : decideWinner(server);
		Component title = ffa ? FfaGame.resultTitle() : winner == null
				? Component.translatable("message.touhoumod.match.draw").withStyle(ChatFormatting.WHITE)
				: Component.translatable("message.touhoumod.match.win", winner.displayName());
		Component subtitle = ffa ? FfaGame.resultSubtitle() : Component.translatable("message.touhoumod.match.result",
				Zones.ownedBy(server, ZoneTeam.BLUE), Zones.ownedBy(server, ZoneTeam.RED));
		List<Component> lines = ffa ? FfaGame.resultLines() : List.of();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			title(player, title, subtitle);
			player.sendSystemMessage(Component.empty().append(title).append(" ").append(subtitle));
			lines.forEach(player::sendSystemMessage);
			MatchConfig.END_SOUND.playTo(player);
		}
		syncAll(server);
		MatchEvents.ENDED.invoker().onEnded(server, winner, false);
	}

	/** 점령지 수 → 바닥 겹 수 합계 순으로 비교. 같으면 null (무승부). */
	public static ZoneTeam decideWinner(MinecraftServer server) {
		Map<ZoneTeam, Integer> zones = new EnumMap<>(ZoneTeam.class);
		Map<ZoneTeam, Integer> rings = new EnumMap<>(ZoneTeam.class);
		for (CaptureZone zone : Zones.all(server)) {
			if (zone.owner() != null) {
				zones.merge(zone.owner(), 1, Integer::sum);
				rings.merge(zone.owner(), zone.claimedRings(), Integer::sum);
			}
		}
		int compare = Integer.compare(zones.getOrDefault(ZoneTeam.BLUE, 0), zones.getOrDefault(ZoneTeam.RED, 0));
		if (compare == 0) {
			compare = Integer.compare(rings.getOrDefault(ZoneTeam.BLUE, 0), rings.getOrDefault(ZoneTeam.RED, 0));
		}
		return compare > 0 ? ZoneTeam.BLUE : compare < 0 ? ZoneTeam.RED : null;
	}

	/** m:ss */
	public static String format(int ticks) {
		int seconds = (ticks + 19) / 20;
		return (seconds / 60) + ":" + String.format("%02d", seconds % 60);
	}

	private static void title(ServerPlayer player, Component title, Component subtitle) {
		player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 20));
		player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
		player.connection.send(new ClientboundSetTitleTextPacket(title));
	}

	private static void syncAll(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			syncTo(player);
		}
	}

	private static void syncTo(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, MatchSyncPayload.TYPE)) {
			ServerPlayNetworking.send(player, new MatchSyncPayload(running, remainingTicks()));
		}
	}
}

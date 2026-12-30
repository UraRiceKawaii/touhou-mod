package com.touhoumod.match;

import com.touhoumod.team.Relations;
import com.touhoumod.TouhouMod;
import com.touhoumod.respawn.DeathCleanup;
import com.touhoumod.team.Teams;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelData;

import java.util.Set;

/**
 * 게임 중 관전 유저: 블루, 레드 어느 팀에도 속하지 않은 플레이어.
 *
 * <ul>
 *   <li>게임이 시작될 때 팀이 없는 플레이어, 게임 중에 들어온 팀 없는 플레이어, 게임 중에 팀을 나간 플레이어는
 *       바로 관전 모드(스펙테이터)가 된다. 원래 게임 모드는 플레이어에 저장된다 (서버를 껐다 켜도 남는다).</li>
 *   <li>게임이 끝날 때까지 다른 게임 모드로 바꿀 수 없다 (/gamemode, F3+F4, OP 명령어 모두: {@code mixin/SpectatorLockMixin}).
 *       팀에 들어가는 것도 막는다 (팀 선택 아이템, /touhou team: {@link Teams#join}, 바닐라 /team은 매 틱 다시 뺀다).</li>
 *   <li>게임이 끝나면(강제 종료 포함) 원래 게임 모드로 돌아오고 월드 기본 스폰 지점으로 이동한다.
 *       게임 중에 나갔다가 게임이 끝난 뒤 들어오면 들어올 때 돌려준다.</li>
 * </ul>
 * 점령, 기여도, 경험치, 궁극기 게이지는 팀이 있어야 쌓이므로 관전 유저는 영향을 주지 않는다.
 * 점령 현황, 사망 메시지, 게임 진행 알림, 결과 화면은 모든 접속자에게 보내므로 관전 유저도 똑같이 본다.
 */
public final class Spectators {
	/** 관전 모드가 되기 전의 게임 모드. 있으면 지금 관전 유저다. */
	private static final AttachmentType<GameType> ORIGINAL_MODE = AttachmentRegistry.create(
			TouhouMod.id("spectator_original_mode"),
			builder -> builder.persistent(GameType.CODEC).copyOnDeath());

	private Spectators() {
	}

	public static void register() {
		MatchEvents.STARTED.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				enforce(player);
			}
		});
		MatchEvents.ENDED.register((server, winner, forced) -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				restore(player);
			}
		});
		ServerPlayerEvents.JOIN.register(player -> {
			if (Match.isRunning()) {
				enforce(player); // 게임 중에 들어온 팀 없는 플레이어
			} else {
				restore(player); // 게임 중에 나갔다가 게임이 끝난 뒤 들어온 관전 유저
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(Spectators::tick);
	}

	/** 지금 관전 유저인지 (게임 중에 관전 모드가 된 플레이어). */
	public static boolean isSpectating(ServerPlayer player) {
		return player.hasAttached(ORIGINAL_MODE);
	}

	/** 게임 중이고 관전 유저라 팀에 들어갈 수 없는지. 막혔으면 본인에게 알린다. */
	public static boolean blocksTeamJoin(ServerPlayer player) {
		if (Match.isRunning() && isSpectating(player)) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.spectator.no_team_join")
					.withStyle(ChatFormatting.RED));
			return true;
		}
		return false;
	}

	/** 게임 중 관전 유저가 관전 모드 밖으로 바꾸려는지. 막혔으면 본인에게 알린다. */
	public static boolean blocksGameModeChange(ServerPlayer player, GameType mode) {
		if (mode != GameType.SPECTATOR && Match.isRunning() && isSpectating(player)) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.spectator.locked")
					.withStyle(ChatFormatting.RED));
			return true;
		}
		return false;
	}

	/** 게임 중에 팀을 나가면 Teams가 바로 부른다. */
	public static void onLeftTeam(ServerPlayer player) {
		if (Match.isRunning()) {
			enforce(player);
		}
	}

	private static void tick(MinecraftServer server) {
		if (!Match.isRunning()) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			enforce(player);
		}
	}

	/** 게임 중: 참가 중이 아니면(팀전: 팀 없음, 개인전: 참가자 아님) 관전 모드로, 관전 유저가 (바닐라 /team 등으로) 팀에 들어갔으면 다시 뺀다. */
	private static void enforce(ServerPlayer player) {
		if (isSpectating(player)) {
			if (Teams.get(player) != null) {
				player.level().getScoreboard().removePlayerFromTeam(player.getScoreboardName());
			}
			if (player.gameMode() != GameType.SPECTATOR) {
				player.setGameMode(GameType.SPECTATOR);
			}
			return;
		}
		if (Relations.isPlaying(player)) {
			return;
		}
		DeathCleanup.run(player); // 걸린 상태, 강제 이동, 스킬 진행, 점령 시도를 모두 정리
		player.setAttached(ORIGINAL_MODE, player.gameMode());
		player.setGameMode(GameType.SPECTATOR);
		player.sendSystemMessage(Component.translatable("message.touhoumod.spectator.started")
				.withStyle(ChatFormatting.GRAY));
	}

	/** 관전 유저면 원래 게임 모드로 돌려주고 월드 기본 스폰 지점으로 보낸다. */
	private static void restore(ServerPlayer player) {
		GameType original = player.getAttached(ORIGINAL_MODE);
		if (original == null) {
			return;
		}
		player.removeAttached(ORIGINAL_MODE); // 먼저 지워야 게임 모드 잠금에 걸리지 않는다
		player.setGameMode(original);
		MinecraftServer server = player.level().getServer();
		LevelData.RespawnData spawn = server.overworld().getRespawnData();
		ServerLevel level = server.getLevel(spawn.dimension());
		if (level == null) {
			level = server.overworld();
		}
		BlockPos pos = spawn.pos();
		player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.of(), spawn.yaw(), spawn.pitch(),
				true);
		player.resetFallDistance();
		player.sendSystemMessage(Component.translatable("message.touhoumod.spectator.ended")
				.withStyle(ChatFormatting.GRAY));
	}
}

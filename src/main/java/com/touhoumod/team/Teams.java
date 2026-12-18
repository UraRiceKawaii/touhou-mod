package com.touhoumod.team;

import com.touhoumod.match.Spectators;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.Optional;

/**
 * 팀 소속 확인과 변경. 다른 코드는 이 클래스로만 팀을 다룬다.
 *
 * <p>팀은 마인크래프트 스코어보드 팀(touhou_blue, touhou_red)으로 저장된다.
 * 그래서 이름 색이 팀 색으로 바뀌고, 월드를 껐다 켜도 유지되며, 클라이언트도 팀을 안다.
 * 팀 안 공격 금지(friendly fire 끔)도 켜 두어 바닐라 공격도 같은 팀끼리 막힌다.
 * 스킬 판정에서의 같은 팀 제외는 {@code SkillTargets.isValidTarget}이 {@link #allied}로 처리한다.
 */
public final class Teams {
	private Teams() {
	}

	/** 엔티티의 팀. 플레이어가 아니거나 팀이 없으면 null. 클라이언트에서도 쓸 수 있다. */
	public static ZoneTeam get(Entity entity) {
		if (!(entity instanceof Player player)) {
			return null;
		}
		PlayerTeam team = player.getTeam();
		if (team == null) {
			return null;
		}
		for (ZoneTeam zoneTeam : ZoneTeam.values()) {
			if (zoneTeam.scoreboardName().equals(team.getName())) {
				return zoneTeam;
			}
		}
		return null;
	}

	/** 둘 다 팀이 있고 같은 팀인지 (같은 팀끼리는 평타, 스킬, 궁극기 모두 맞지 않는다). */
	public static boolean allied(Entity a, Entity b) {
		ZoneTeam team = get(a);
		return team != null && team == get(b);
	}

	/** 둘 다 팀이 있고 서로 다른 팀인지. */
	public static boolean enemies(Entity a, Entity b) {
		ZoneTeam ta = get(a);
		ZoneTeam tb = get(b);
		return ta != null && tb != null && ta != tb;
	}

	/** 팀에 들어간다 (다른 팀이었다면 옮긴다). */
	public static void join(ServerPlayer player, ZoneTeam team) {
		if (Spectators.blocksTeamJoin(player)) {
			return; // 게임 중 관전 유저는 팀에 들어갈 수 없다
		}
		Scoreboard scoreboard = player.level().getScoreboard();
		scoreboard.addPlayerToTeam(player.getScoreboardName(), ensureTeam(scoreboard, team));
		player.sendSystemMessage(Component.translatable("message.touhoumod.team.joined", team.displayName()));
	}

	/** 팀에서 나온다. 점령전 팀이 아니면(다른 스코어보드 팀) 건드리지 않는다. */
	public static void leave(ServerPlayer player) {
		ZoneTeam current = get(player);
		if (current == null) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.team.none"));
			return;
		}
		player.level().getScoreboard().removePlayerFromTeam(player.getScoreboardName());
		player.sendSystemMessage(Component.translatable("message.touhoumod.team.left", current.displayName()));
		Spectators.onLeftTeam(player); // 게임 중에 팀을 나가면 바로 관전 모드
	}

	private static PlayerTeam ensureTeam(Scoreboard scoreboard, ZoneTeam team) {
		PlayerTeam playerTeam = scoreboard.getPlayerTeam(team.scoreboardName());
		if (playerTeam == null) {
			playerTeam = scoreboard.addPlayerTeam(team.scoreboardName());
		}
		if (playerTeam.getColor().orElse(null) != team.nameColor()) {
			playerTeam.setColor(Optional.of(team.nameColor()));
		}
		if (playerTeam.isAllowFriendlyFire()) {
			playerTeam.setAllowFriendlyFire(false);
		}
		playerTeam.setDisplayName(Component.translatable("team.touhoumod." + team.id()));
		return playerTeam;
	}
}

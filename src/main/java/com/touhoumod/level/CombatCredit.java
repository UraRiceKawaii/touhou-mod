package com.touhoumod.level;

import com.touhoumod.team.Teams;
import com.touhoumod.util.Ticks;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 킬 / 어시스트 / 역전 보너스 경험치.
 *
 * <ul>
 *   <li>적 팀 플레이어에게 데미지를 줄 때마다 "누가 언제 때렸는지"를 기록한다.</li>
 *   <li>죽으면 ({@link #onDeath}, 즉시 부활 직전에 {@code Respawns}가 부른다):
 *     <ul>
 *       <li>킬: 데미지 출처가 적 플레이어면 그 사람. 아니면(용암, 공허 등) 최근
 *           {@link LevelConfig#ASSIST_WINDOW_SECONDS}초 안에 마지막으로 때린 적.</li>
 *       <li>역전 보너스: 죽은 사람 레벨이 킬한 사람보다 높으면 차이 1당 {@link LevelConfig#COMEBACK_XP_PER_LEVEL}.</li>
 *       <li>어시스트: 최근 {@link LevelConfig#ASSIST_WINDOW_SECONDS}초 안에 데미지를 준, 킬한 사람이 아닌 모두.</li>
 *     </ul>
 *   </li>
 * </ul>
 * 죽은 사람의 기록은 죽으면 지운다.
 */
public final class CombatCredit {
	/** 피해자 → (공격자 → 마지막으로 때린 서버 틱). 공격자는 때린 순서대로. */
	private static final Map<UUID, LinkedHashMap<UUID, Integer>> DAMAGERS = new HashMap<>();
	/** 마지막으로 죽은 서버 틱. */
	private static final Map<UUID, Integer> DIED_AT = new HashMap<>();

	private CombatCredit() {
	}

	static void register() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, taken, blocked) -> {
			if (!blocked && entity instanceof ServerPlayer victim && source.getEntity() instanceof ServerPlayer attacker
					&& Teams.enemies(victim, attacker)) {
				int now = victim.level().getServer().getTickCount();
				// 막타는 이 이벤트보다 먼저 즉시 부활 처리(onDeath)가 되므로, 같은 틱에 죽었으면 기록하지 않는다.
				if (DIED_AT.getOrDefault(victim.getUUID(), -1) == now) {
					return;
				}
				LinkedHashMap<UUID, Integer> map = DAMAGERS.computeIfAbsent(victim.getUUID(), id -> new LinkedHashMap<>());
				map.remove(attacker.getUUID()); // 마지막에 때린 사람이 맨 뒤로 가게
				map.put(attacker.getUUID(), now);
			}
		});
		ServerPlayerEvents.LEAVE.register(player -> {
			DAMAGERS.remove(player.getUUID());
			DIED_AT.remove(player.getUUID());
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			DAMAGERS.clear();
			DIED_AT.clear();
		});
	}

	/** 팀이 있는 플레이어가 죽었을 때 (즉시 부활 직전). */
	public static void onDeath(ServerPlayer victim, DamageSource source) {
		MinecraftServer server = victim.level().getServer();
		LinkedHashMap<UUID, Integer> damagers = DAMAGERS.remove(victim.getUUID());
		int now = server.getTickCount();
		DIED_AT.put(victim.getUUID(), now);
		int window = Ticks.fromSeconds(LevelConfig.ASSIST_WINDOW_SECONDS);

		Map<UUID, ServerPlayer> recent = new LinkedHashMap<>();
		if (damagers != null) {
			damagers.forEach((id, tick) -> {
				ServerPlayer player = server.getPlayerList().getPlayer(id);
				if (now - tick <= window && player != null && Teams.enemies(victim, player)) {
					recent.put(id, player);
				}
			});
		}

		ServerPlayer killer = null;
		if (source.getEntity() instanceof ServerPlayer attacker && Teams.enemies(victim, attacker)) {
			killer = attacker;
		} else {
			for (ServerPlayer player : recent.values()) {
				killer = player; // 맨 뒤 = 마지막으로 때린 사람
			}
		}

		int victimLevel = PlayerLevels.level(victim);
		if (killer != null) {
			int diff = victimLevel - PlayerLevels.level(killer); // 킬 경험치를 받기 전 레벨로 비교
			PlayerLevels.grant(killer, LevelConfig.KILL_XP, XpSource.KILL);
			if (diff > 0) {
				PlayerLevels.grant(killer, diff * LevelConfig.COMEBACK_XP_PER_LEVEL, XpSource.COMEBACK);
			}
		}
		for (ServerPlayer player : recent.values()) {
			if (player != killer) {
				PlayerLevels.grant(player, LevelConfig.ASSIST_XP, XpSource.ASSIST);
			}
		}
	}
}

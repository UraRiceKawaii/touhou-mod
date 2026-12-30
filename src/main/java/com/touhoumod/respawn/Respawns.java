package com.touhoumod.respawn;

import com.touhoumod.ffa.FfaConfig;
import com.touhoumod.ffa.FfaRespawns;
import com.touhoumod.match.MatchModes;
import com.touhoumod.team.Relations;
import com.touhoumod.skill.SkillCasts;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.level.CombatCredit;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.skill.DashManager;
import com.touhoumod.team.Teams;
import com.touhoumod.team.ZoneTeam;
import com.touhoumod.util.Ticks;
import com.touhoumod.zone.ZoneCapture;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 즉시 부활. 팀이 있는 플레이어가 죽으면 사망 화면 없이 바로 팀 부활 포인트(없으면 월드 기본 스폰)에서 살아난다.
 *
 * <ul>
 *   <li>실제로는 죽지 않으므로 아이템, 경험치를 떨어뜨리지 않고 캐릭터, 스킬 아이템, 궁극기 게이지도 그대로다.</li>
 *   <li>체력 최대, 모든 효과와 불 제거, 돌진, 충전 중인 스킬 취소, 내부 쿨타임 초기화.</li>
 *   <li>부활 직후 {@link RespawnConfig#INVULNERABLE_SECONDS}초 무적. 평타나 스킬을 쓰면 바로 풀린다.</li>
 * </ul>
 * 부활 보호가 있으면 부활 포인트로 가지 않고 그 자리에서 다시 일어난다 ({@link ReviveGuards}).
 * 팀이 없는 플레이어는 바닐라 그대로 죽는다.
 * 게임이 시작되면 팀이 있는 플레이어를 모두 자기 팀 부활 포인트로 보낸다 ({@link #sendTeamsToSpawn}).
 */
public final class Respawns {
	/** 무적이 남은 틱. */
	private static final Map<UUID, Integer> PROTECTED = new HashMap<>();
	/** 부활할 때마다 1씩 늘어난다. 시전 중인 스킬이 부활 후에도 이어지지 않게 비교하는 데 쓴다. */
	private static final Map<UUID, Integer> LIVES = new HashMap<>();
	/** 마지막으로 부활(즉시 부활, 부활 보호로 일어남)한 서버 틱. 그 틱 동안은 상태 효과, 강제 이동, 위치 고정이 걸리지 않는다. */
	private static final Map<UUID, Integer> REVIVED_AT = new HashMap<>();

	private static int age;

	private Respawns() {
	}

	public static void register() {
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			if (entity instanceof ServerPlayer player && shouldInstantRespawn(player)) {
				if (ReviveGuards.tryRevive(player, source)) {
					LIVES.merge(player.getUUID(), 1, Integer::sum); // 진행 중이던 스킬 작업이 이어지지 않게
					markRevived(player);
				} else {
					respawn(player, source);
				}
				return false;
			}
			return true;
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				!isProtected(entity) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY));
		ServerPlayerEvents.LEAVE.register(player -> {
			PROTECTED.remove(player.getUUID());
			REVIVED_AT.remove(player.getUUID());
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			PROTECTED.clear();
			LIVES.clear();
			REVIVED_AT.clear();
		});
		ServerTickEvents.END_SERVER_TICK.register(Respawns::tick);
		MatchEvents.STARTED.register(Respawns::sendTeamsToSpawn); // 게임 시작: 모두 자기 팀 부활 포인트로
		SpawnZones.register();
		ReviveGuards.register();
		DeathCleanup.register();
	}

	private static boolean shouldInstantRespawn(ServerPlayer player) {
		return Relations.isPlaying(player) && !player.isSpectator();
	}

	/** 부활 직후 무적 중인지. 무적 중인 플레이어는 스킬 대상에서도 빠진다. */
	public static boolean isProtected(Entity entity) {
		return entity instanceof ServerPlayer && PROTECTED.containsKey(entity.getUUID());
	}

	/** 무적을 바로 푼다 (평타, 스킬 사용 시). */
	public static void endProtection(ServerPlayer player) {
		PROTECTED.remove(player.getUUID());
	}

	/**
	 * entity가 이번 서버 틱에 부활했는지 (즉시 부활 또는 부활 보호). 죽인 공격이 끝난 뒤 이어서 거는 상태 효과나
	 * 강제 이동이 부활한 플레이어에게 걸리지 않게 {@link com.touhoumod.effect.MotionGuard}가 쓴다.
	 */
	public static boolean justRevived(Entity entity) {
		if (!(entity instanceof ServerPlayer player)) {
			return false;
		}
		Integer tick = REVIVED_AT.get(player.getUUID());
		return tick != null && tick == player.level().getServer().getTickCount();
	}

	private static void markRevived(ServerPlayer player) {
		REVIVED_AT.put(player.getUUID(), player.level().getServer().getTickCount());
	}

	/** 지금까지 부활한 횟수. 스킬 작업이 시작할 때 기억해 두고, 바뀌면 사용자가 그 사이 부활한 것. */
	public static int life(UUID playerId) {
		return LIVES.getOrDefault(playerId, 0);
	}

	private static void respawn(ServerPlayer player, DamageSource source) {
		MinecraftServer server = player.level().getServer();
		ReviveGuards.cancel(player);
		announceDeath(server, player);
		CombatCredit.onDeath(player, source); // 킬, 어시스트, 역전 보너스 경험치 + 기여도
		// 적에게 맞아 죽었으면 점령 시도는 "맞아서 끊김"으로 처리한다 (점령 끊기 기여도). 아래 정리에서는 그냥 빠진다.
		if (source.getEntity() instanceof ServerPlayer attacker && Relations.isEnemy(player, attacker)) {
			ZoneCapture.interruptByAttack(player, attacker);
		}
		LIVES.merge(player.getUUID(), 1, Integer::sum);
		markRevived(player); // 이번 틱 동안 상태 효과, 강제 이동, 위치 고정이 걸리지 않게

		// 상태 초기화: 텔레포트하기 전에 모든 상태 효과, 강제 이동, 스킬 진행, 속도를 먼저 정리한다
		// (강제 이동이 남아 있으면 부활 위치를 덮어써서 죽은 자리로 되돌려 놓는다)
		DeathCleanup.run(player);
		player.clearFire();
		player.stopRiding();
		player.setHealth(player.getMaxHealth());
		player.setAirSupply(player.getMaxAirSupply());
		player.resetFallDistance();
		player.setDeltaMovement(Vec3.ZERO);

		// 이동
		ZoneTeam team = Teams.get(player);
		Target target = team == null ? null : spawnTarget(server, team);
		if (target == null && team == null) {
			target = ffaTarget(server, player); // 개인전: 개인전 부활 지점
		}
		if (target == null) {
			target = worldSpawn(server, player);
		}
		moveTo(player, target);

		PROTECTED.put(player.getUUID(), Ticks.fromSecondsAtLeastOne(MatchModes.isFfa()
				? FfaConfig.RESPAWN_INVULNERABLE_SECONDS : RespawnConfig.INVULNERABLE_SECONDS));
		player.sendOverlayMessage(Component.translatable("message.touhoumod.respawned"));
	}

	private record Target(ServerLevel level, Vec3 pos, float yaw) {
	}

	/** 개인전 부활 위치 ({@link FfaRespawns#choose}). 개인전이 아니거나 부활 지점이 없으면 null. */
	private static Target ffaTarget(MinecraftServer server, ServerPlayer player) {
		FfaRespawns.Choice choice = FfaRespawns.choose(server, player);
		return choice == null ? null : new Target(choice.level(), choice.pos(), player.getYRot());
	}

	private static void moveTo(ServerPlayer player, Target target) {
		player.teleportTo(target.level(), target.pos().x, target.pos().y, target.pos().z, Set.of(),
				target.yaw(), 0.0f, true);
		player.setDeltaMovement(Vec3.ZERO);
		player.needsSync = true; // 넉백 등 남은 속도를 클라이언트에서도 지운다
	}

	/** player가 지금 죽으면 부활할 위치 (팀 부활 포인트, 없으면 월드 기본 스폰. 개인전은 개인전 부활 지점). 없으면 null. CC 사망 테스트용. */
	public static Vec3 respawnPosition(ServerPlayer player) {
		ZoneTeam team = Teams.get(player);
		if (team == null) {
			Target ffa = ffaTarget(player.level().getServer(), player);
			return ffa == null ? null : ffa.pos();
		}
		MinecraftServer server = player.level().getServer();
		Target target = spawnTarget(server, team);
		return (target != null ? target : worldSpawn(server, player)).pos();
	}

	/** team의 부활 포인트가 설치되어 있고 그 차원이 있는지 (게임 시작 조건). */
	public static boolean hasSpawnPoint(MinecraftServer server, ZoneTeam team) {
		return spawnTarget(server, team) != null;
	}

	/** team 부활 포인트의 위치와 방향 (부활할 때와 같음). 없으면 null. */
	private static Target spawnTarget(MinecraftServer server, ZoneTeam team) {
		return SpawnPoints.get(server, team)
				.map(point -> new Target(server.getLevel(point.dimension()), point.pos(), point.yaw()))
				.filter(t -> t.level() != null)
				.orElse(null);
	}

	/**
	 * 게임 시작: 팀이 있는 플레이어를 모두 자기 팀 부활 포인트로 보낸다 (부활할 때와 같은 위치, 바라보는 방향).
	 * 체력은 최대로, 떨어지던 속도 등 움직임은 초기화한다. 팀이 없는 플레이어는 그 자리에 둔다.
	 * (모든 팀의 부활 포인트가 있어야 게임이 시작된다: {@link com.touhoumod.match.Match#start})
	 * 진행 중이던 돌진, 충전, 고정됨 등은 풀고 보낸다 (고정됨이 남아 있으면 원래 자리로 되돌려지므로).
	 */
	private static void sendTeamsToSpawn(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			ZoneTeam team = Teams.get(player);
			if (team == null || !player.isAlive()) {
				continue;
			}
			Target target = spawnTarget(server, team);
			if (target == null) {
				continue;
			}
			DashManager.stop(player);
			ZoneCapture.interrupt(player);
			SkillCasts.cancelCharge(player);
			SkillCasts.interruptChannel(player);
			ModEffects.clearAll(player);
			player.stopRiding();
			player.resetFallDistance();
			player.setHealth(player.getMaxHealth());
			moveTo(player, target);
		}
	}

	/** 월드 기본 스폰 지점 (바닐라처럼 주변의 안전한 칸을 찾는다). */
	private static Target worldSpawn(MinecraftServer server, ServerPlayer player) {
		ServerLevel level = server.findRespawnDimension();
		LevelData.RespawnData data = server.getRespawnData();
		BlockPos pos = player.adjustSpawnLocation(level, data.pos());
		return new Target(level, new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5), data.yaw());
	}

	/** 바닐라처럼 사망 메시지를 알린다 (게임 규칙 showDeathMessages가 켜져 있을 때). */
	private static void announceDeath(MinecraftServer server, ServerPlayer player) {
		if (server.getGameRules().get(GameRules.SHOW_DEATH_MESSAGES)) {
			Component message = player.getCombatTracker().getDeathMessage();
			server.getPlayerList().broadcastSystemMessage(message, false);
		}
	}

	// ---------- 매 틱: 무적 시간, 파티클 ----------

	private static void tick(MinecraftServer server) {
		age++;
		Iterator<Map.Entry<UUID, Integer>> it = PROTECTED.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Integer> entry = it.next();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			int left = entry.getValue() - 1;
			if (player == null || left <= 0) {
				it.remove();
				continue;
			}
			entry.setValue(left);
			if (age % RespawnConfig.PROTECTION_PARTICLE_INTERVAL == 0) {
				drawProtection(player);
			}
		}
		if (age % RespawnConfig.SPAWN_POINT_PARTICLE_INTERVAL == 0) {
			SpawnPoints.all(server).forEach((team, point) -> drawSpawnPoint(server, team, point));
		}
	}

	/** 무적 표시: 몸을 도는 흰색, 팀 색 점 고리. */
	private static void drawProtection(ServerPlayer player) {
		ServerLevel level = player.level();
		ZoneTeam team = Teams.get(player);
		DustParticleOptions white = new DustParticleOptions(RespawnConfig.PROTECTION_COLOR, RespawnConfig.PROTECTION_PARTICLE_SIZE);
		DustParticleOptions teamColor = team == null ? white
				: new DustParticleOptions(team.rgb(), RespawnConfig.PROTECTION_PARTICLE_SIZE);
		int n = RespawnConfig.PROTECTION_RING_POINTS;
		double spin = (age % RespawnConfig.PROTECTION_SPIN_TICKS) / (double) RespawnConfig.PROTECTION_SPIN_TICKS * Math.PI * 2.0;
		for (int i = 0; i < n; i++) {
			double angle = spin + i * Math.PI * 2.0 / n;
			double height = player.getBbHeight() * (i % 2 == 0 ? 0.3 : 0.75);
			double x = player.getX() + Math.cos(angle) * RespawnConfig.PROTECTION_RING_RADIUS;
			double z = player.getZ() + Math.sin(angle) * RespawnConfig.PROTECTION_RING_RADIUS;
			level.sendParticles(i % 2 == 0 ? white : teamColor, false, true, x, player.getY() + height, z,
					1, 0.0, 0.0, 0.0, 0.0);
		}
	}

	/** 부활 포인트: 은은하게 피어오르는 팀 색 점. */
	private static void drawSpawnPoint(MinecraftServer server, ZoneTeam team, SpawnPoint point) {
		ServerLevel level = server.getLevel(point.dimension());
		if (level == null || !level.isLoaded(BlockPos.containing(point.pos()))) {
			return;
		}
		RandomSource random = level.getRandom();
		DustParticleOptions dust = new DustParticleOptions(team.rgb(), RespawnConfig.SPAWN_POINT_PARTICLE_SIZE);
		for (int i = 0; i < RespawnConfig.SPAWN_POINT_PARTICLES; i++) {
			double angle = random.nextDouble() * Math.PI * 2.0;
			double r = Math.sqrt(random.nextDouble()) * RespawnConfig.SPAWN_POINT_RADIUS;
			double y = random.nextDouble() * RespawnConfig.SPAWN_POINT_HEIGHT;
			level.sendParticles(dust, false, false,
					point.pos().x + Math.cos(angle) * r, point.pos().y + y, point.pos().z + Math.sin(angle) * r,
					1, 0.0, 0.0, 0.0, 0.0);
		}
	}
}

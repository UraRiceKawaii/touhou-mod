package com.touhoumod.level;

import com.touhoumod.ffa.FfaConfig;
import com.touhoumod.ffa.FfaZones;
import com.touhoumod.team.Relations;
import com.touhoumod.TouhouMod;
import com.touhoumod.match.Match;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.network.LevelSyncPayload;
import com.touhoumod.team.Teams;
import com.touhoumod.util.Ticks;
import com.touhoumod.zone.ZoneEvents;
import com.touhoumod.zone.Zones;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 플레이어 레벨과 경험치. 수치는 {@link LevelConfig}.
 *
 * <ul>
 *   <li>레벨 1부터, 최대 {@link LevelConfig#maxLevel()}. 만렙 이후 얻는 경험치는 버린다.</li>
 *   <li>게임을 시작하면 모든 플레이어가 1레벨 0경험치로, 캐릭터를 바꿔도 그 플레이어만 초기화된다.
 *       죽어도(즉시 부활) 유지된다. 서버 메모리에만 있고 월드에 저장하지 않는다 (게임 상태처럼).</li>
 *   <li>공격력: 레벨이 오를 때마다 기본값의 {@link LevelConfig#ATTACK_BONUS_PER_LEVEL}만큼.
 *       평타는 공격력 속성에 배율 수정치를 붙여서, 스킬은 {@code SkillContext#skillDamage()}가
 *       {@link #attackMultiplier}를 곱해서 "공격력 × 배율" 부분에만 적용된다. 고정 데미지는 그대로.</li>
 *   <li>최대 체력: 레벨이 오를 때마다 캐릭터 기본 최대 체력의 {@link LevelConfig#HEALTH_BONUS_PER_LEVEL}만큼.
 *       레벨 업 때 늘어난 만큼 현재 체력도 찬다. 레벨이 초기화되면 원래대로 돌아간다.</li>
 *   <li>팀이 없는 플레이어는 경험치를 얻지 않는다.</li>
 * </ul>
 * 경험치를 주는 곳: 점령지 서 있기(여기 {@link #tick}), 점령 성공(여기 {@link #onCaptured}),
 * 킬/어시스트/역전({@link CombatCredit}).
 */
public final class PlayerLevels {
	private static final Identifier MODIFIER_ID = TouhouMod.id("level");

	private static final class Progress {
		int totalXp;
		/** 우리 팀 점령지에 서 있던 틱 (1초 모이면 경험치). */
		int standTicks;
		/** 서 있기 경험치 중 아직 주지 않은 소수점 부분. */
		double standXp;
	}

	private static final Map<UUID, Progress> PROGRESS = new HashMap<>();

	private PlayerLevels() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(PlayerLevels::tick);
		MatchEvents.STARTED.register(PlayerLevels::resetAll);
		ZoneEvents.CAPTURED.register((level, zone, previous, team, capturers) ->
				onCaptured(capturers, capturers.size()));
		ServerPlayerEvents.JOIN.register(player -> {
			applyModifier(player);
			sync(player, 0, null, false);
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			applyModifier(newPlayer);
			sync(newPlayer, 0, null, false);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> PROGRESS.clear());
		CombatCredit.register();
		XpLog.register();
		PlayerStatusSync.register();
	}

	// ===================== 읽기 =====================

	public static int totalXp(ServerPlayer player) {
		Progress progress = PROGRESS.get(player.getUUID());
		return progress == null ? 0 : progress.totalXp;
	}

	public static int level(ServerPlayer player) {
		return LevelConfig.levelFor(totalXp(player));
	}

	/** 공격력 배율 (1레벨 1.0). 스킬 데미지의 "공격력 × 배율" 부분에 곱한다. */
	public static double attackMultiplier(ServerPlayer player) {
		return LevelConfig.attackMultiplier(level(player));
	}

	// ===================== 바꾸기 =====================

	/** 접속 중인 모든 플레이어를 1레벨 0경험치로 (게임 시작). 접속하지 않은 플레이어 기록도 지운다. */
	public static void resetAll(MinecraftServer server) {
		PROGRESS.clear();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			applyModifier(player);
			sync(player, 0, null, false);
		}
	}

	/** 이 플레이어만 1레벨 0경험치로 (캐릭터 변경). */
	public static void reset(ServerPlayer player) {
		PROGRESS.remove(player.getUUID());
		applyModifier(player);
		sync(player, 0, null, false);
	}

	/** 경험치를 xp로 되돌린다 (레이싱이 끝난 뒤, {@code race.RaceSnapshot}). */
	public static void restore(ServerPlayer player, int xp) {
		reset(player);
		if (xp > 0) {
			Progress progress = new Progress();
			progress.totalXp = Math.min(LevelConfig.maxTotalXp(), xp);
			PROGRESS.put(player.getUUID(), progress);
			applyModifier(player);
			sync(player, 0, null, false);
		}
	}

	/** 지금 경험치를 얻을 수 있는지 (팀 있음, 게임 중). */
	public static boolean canGain(ServerPlayer player) {
		return Relations.isPlaying(player) && (Match.isRunning() || !LevelConfig.XP_ONLY_DURING_MATCH);
	}

	/**
	 * 경험치를 준다. 팀이 없거나 게임 중이 아니면 무시. 만렙을 넘는 부분은 버린다.
	 * 알림, 레벨 업 연출, 공격력 갱신, 기록까지 여기서 한다.
	 */
	public static void grant(ServerPlayer player, int amount, XpSource source) {
		if (amount <= 0 || !canGain(player)) {
			return;
		}
		Progress progress = PROGRESS.computeIfAbsent(player.getUUID(), id -> new Progress());
		int before = progress.totalXp;
		int after = Math.min(LevelConfig.maxTotalXp(), before + amount);
		int applied = after - before;
		XpLog.record(player, source, applied, amount - applied);
		if (applied <= 0) {
			return;
		}
		progress.totalXp = after;
		int oldLevel = LevelConfig.levelFor(before);
		int newLevel = LevelConfig.levelFor(after);
		boolean levelUp = newLevel > oldLevel;
		if (levelUp) {
			applyModifiers(player, true); // 늘어난 최대 체력만큼 현재 체력도 채움
			levelUpEffects(player);
			if (newLevel >= LevelConfig.maxLevel()) {
				XpLog.reachedMax(player);
			}
		}
		sync(player, applied, source, levelUp);
	}

	// ===================== 매 틱: 점령지 서 있기 =====================

	private static void tick(MinecraftServer server) {
		int perSecond = Ticks.PER_SECOND;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			boolean ffa = FfaZones.isAlone(player); // 개인전: 거점에 혼자 있을 때만
			if (!canGain(player) || !(ffa || Zones.standingInOwnedZone(player))) {
				continue;
			}
			Progress progress = PROGRESS.computeIfAbsent(player.getUUID(), id -> new Progress());
			if (++progress.standTicks >= perSecond) {
				progress.standTicks = 0;
				// 소수점 경험치는 모아 뒀다가 1이 넘으면 준다 (2.5 → 2, 3, 2, 3 ...)
				progress.standXp += ffa ? FfaConfig.XP_ZONE_PER_SECOND : LevelConfig.STAND_XP_PER_SECOND;
				int whole = (int) Math.floor(progress.standXp + 1.0e-9);
				progress.standXp -= whole;
				grant(player, whole, XpSource.STAND);
			}
		}
	}

	/** 점령 성공: 기본 경험치 × 인원 보너스를 참여자끼리 똑같이 나눈다 (반올림). */
	private static void onCaptured(Iterable<ServerPlayer> capturers, int count) {
		int each = LevelConfig.captureXpEach(count);
		for (ServerPlayer player : capturers) {
			grant(player, each, XpSource.CAPTURE);
		}
	}

	// ===================== 공격력 =====================

	/** 레벨 수정치를 지금 레벨에 맞춘다. 현재 체력은 새 최대 체력을 넘지 않게만 줄인다. */
	private static void applyModifier(ServerPlayer player) {
		applyModifiers(player, false);
	}

	/**
	 * 레벨 수정치를 지금 레벨에 맞춘다.
	 * <ul>
	 *   <li>공격력: 공격력 속성 전체에 곱해지는 배율 (평타 = 캐릭터 공격력 × 평타 배율 × 레벨 배율).</li>
	 *   <li>최대 체력: 캐릭터 기본 최대 체력(바닐라 20 + 캐릭터 수정치)에 곱해지는 비율로 더한다.</li>
	 * </ul>
	 *
	 * @param healGained true면 늘어난 최대 체력만큼 현재 체력도 채운다 (레벨 업).
	 */
	private static void applyModifiers(ServerPlayer player, boolean healGained) {
		int level = level(player);
		setModifier(player.getAttribute(Attributes.ATTACK_DAMAGE), LevelConfig.attackMultiplier(level) - 1.0,
				AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

		float oldMax = player.getMaxHealth();
		// ADD_MULTIPLIED_BASE: (기본값 + 더하기 수정치) × 비율 = 캐릭터 최대 체력 × 비율
		setModifier(player.getAttribute(Attributes.MAX_HEALTH), LevelConfig.healthMultiplier(level) - 1.0,
				AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		float newMax = player.getMaxHealth();
		if (healGained && newMax > oldMax && player.isAlive()) {
			player.setHealth(Math.min(newMax, player.getHealth() + (newMax - oldMax)));
		} else if (player.getHealth() > newMax) {
			player.setHealth(newMax);
		}
	}

	private static void setModifier(AttributeInstance instance, double amount, AttributeModifier.Operation operation) {
		if (instance == null) {
			return;
		}
		instance.removeModifier(MODIFIER_ID);
		if (amount != 0.0) {
			instance.addTransientModifier(new AttributeModifier(MODIFIER_ID, amount, operation));
		}
	}

	// ===================== 연출, 동기화 =====================

	/** 효과음(본인)과 몸 주변 파티클(주변 모두에게 보임). 화면 가운데 "레벨 업!"은 클라이언트가 그린다. */
	private static void levelUpEffects(ServerPlayer player) {
		LevelConfig.LEVEL_UP_SOUND.playTo(player);
		LevelConfig.LEVEL_UP_SOUND_2.playTo(player);
		ServerLevel level = player.level();
		DustParticleOptions gold = new DustParticleOptions(0xFFD84A, 1.2f);
		int n = LevelConfig.LEVEL_UP_RING_POINTS;
		for (int ring = 0; ring < 3; ring++) {
			double y = player.getY() + 0.1 + ring * player.getBbHeight() * 0.4;
			for (int i = 0; i < n; i++) {
				double angle = (i + ring * 0.5) * Math.PI * 2.0 / n;
				double x = player.getX() + Math.cos(angle) * LevelConfig.LEVEL_UP_RING_RADIUS;
				double z = player.getZ() + Math.sin(angle) * LevelConfig.LEVEL_UP_RING_RADIUS;
				level.sendParticles(gold, true, true, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
			}
		}
		level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, true, true, player.getX(), player.getY() + 1.0,
				player.getZ(), LevelConfig.LEVEL_UP_SPARKLES, 0.4, 0.6, 0.4, 0.35);
		level.sendParticles(ParticleTypes.END_ROD, true, true, player.getX(), player.getY() + 0.5,
				player.getZ(), LevelConfig.LEVEL_UP_SPARKLES / 2, 0.5, 0.2, 0.5, 0.08);
	}

	private static void sync(ServerPlayer player, int gain, XpSource source, boolean levelUp) {
		if (!ServerPlayNetworking.canSend(player, LevelSyncPayload.TYPE)) {
			return;
		}
		int total = totalXp(player);
		int level = LevelConfig.levelFor(total);
		boolean max = level >= LevelConfig.maxLevel();
		int xp = max ? 0 : total - LevelConfig.totalXpAt(level);
		int needed = max ? 0 : LevelConfig.XP_TO_NEXT[level - 1];
		ServerPlayNetworking.send(player, new LevelSyncPayload(level, xp, needed, gain,
				source == null ? -1 : source.ordinal(), levelUp));
	}
}

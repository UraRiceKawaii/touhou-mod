package com.touhoumod.skill;

import com.touhoumod.team.Relations;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.StatusDisplay;
import com.touhoumod.item.SkillItem;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.respawn.Respawns;
import com.touhoumod.respawn.SpawnZoneRules;
import com.touhoumod.team.Teams;
import com.touhoumod.zone.ZoneCapture;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 궁극기가 아닌 스킬의 공통 사용 처리: 즉시 발동 / 충전, 그리고 내부 쿨타임. 스킬마다 정하는 것은 {@link SkillTiming}뿐이다.
 *
 * <ul>
 *   <li>일반 스킬: 우클릭하면 바로 발동한다. 발동한 순간부터 내부 쿨타임이 시작된다.</li>
 *   <li>충전 스킬: 우클릭을 누르고 있는 동안 충전, 떼는 순간({@link #release}) 발동한다.
 *       충전 중에는 행동 불가({@link ModEffects#ACTION_LOCK}: 이동, 점프, 평타, 다른 스킬 불가, 시야는 돌릴 수 있음)이고,
 *       상대 팀(같은 팀이 아닌 다른 생명체)에게 데미지를 받으면 취소된다. 다른 칸으로 바꾸는 등 떼지 않고 사용이 끊겨도 취소.
 *       내부 쿨타임은 발동한 동작(돌진 등, {@link Skill#busy})이 끝난 순간부터 시작된다.</li>
 *   <li>유지형 스킬: 우클릭을 누르고 있는 동안 매 틱 효과({@link Skill#channelTick}), 떼면 끝난다. 유지 중에는 충전과 같은 행동 제한.
 *       일반 데미지로는 끊기지 않고, CC에 걸리면 바로 끊긴다 ({@link #interruptChannel}). 내부 쿨타임은 유지가 끝난 순간부터.</li>
 *   <li>내부 쿨타임: 그 시간이 지나기 전에는 같은 스킬을 다시 쓸 수 없다. 그동안 이동, 점프, 평타, 다른 스킬은 자유롭다.
 *       화면이나 아이템에는 표시하지 않는다. 캐릭터를 바꾸거나 부활하면 초기화된다 ({@link #reset}).
 *       쿨타임 0 모드는 궁극기 게이지에만 적용되고 내부 쿨타임에는 영향이 없다.</li>
 *   <li>발동에 실패하면(예: 바로 앞이 막힌 돌진) 내부 쿨타임 없이 끝난다.</li>
 *   <li>스킬을 발동하면 점령 시도에서 빠지고 부활 무적이 풀린다.</li>
 * </ul>
 */
public final class SkillCasts {
	/** 충전 중인 스킬. */
	private static final class Charge {
		final SkillItem item;
		final SkillContext context;
		/** 최대 충전 시간 (틱). 충전 도중에 수치를 다시 불러와도 시작할 때의 값을 쓴다. */
		final int fullTicks;
		int age;
		boolean full;

		Charge(SkillItem item, SkillContext context) {
			this.item = item;
			this.context = context;
			this.fullTicks = item.timing().fullChargeTicks();
		}

		/** 충전 정도 (0~1). 최대 충전 시간이 0이면 바로 1. */
		double progress() {
			return fullTicks <= 0 ? 1.0 : Math.min(1.0, (double) age / fullTicks);
		}
	}

	/** 충전 중인 플레이어 (한 번에 하나). */
	private static final Map<UUID, Charge> CHARGES = new HashMap<>();
	/** 유지 중인 유지형 스킬. */
	private static final class Channel {
		final SkillItem item;
		final SkillContext context;
		int age;

		Channel(SkillItem item, SkillContext context) {
			this.item = item;
			this.context = context;
		}
	}

	/** 유지 중인 플레이어 (한 번에 하나). */
	private static final Map<UUID, Channel> CHANNELS = new HashMap<>();
	/** 내부 쿨타임: 플레이어별로 스킬 아이템을 다시 쓸 수 있게 되는 서버 틱. */
	private static final Map<UUID, Map<SkillItem, Integer>> COOLDOWNS = new HashMap<>();
	/** 발동한 동작이 아직 진행 중인 충전 스킬: 동작이 끝나면 내부 쿨타임을 시작한다. 그전까지는 다시 쓸 수 없다. */
	private static final Map<UUID, Set<SkillItem>> PENDING = new HashMap<>();

	private SkillCasts() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(SkillCasts::tick);
		ServerPlayerEvents.LEAVE.register(SkillCasts::forget);
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			forget(oldPlayer);
			newPlayer.removeEffect(ModEffects.ACTION_LOCK);
			newPlayer.removeEffect(ModEffects.HELD_WALK);
		});
		// 충전, 그라운드 윙 등 도중 서버가 꺼지거나 나갔던 경우를 대비해 접속 시 행동 제한을 푼다 (효과는 저장되므로).
		ServerPlayerEvents.JOIN.register(player -> {
			player.removeEffect(ModEffects.ACTION_LOCK);
			player.removeEffect(ModEffects.HELD_WALK);
			player.removeEffect(ModEffects.STUNNED);
		});
		// 게임이 끝나면 충전, 유지 중이던 스킬도 끝난다 (스토킹 투명화 등이 남지 않게)
		MatchEvents.ENDED.register((server, winner, forced) -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				cancelCharge(player);
				interruptChannel(player);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				reset(player);
			}
			CHARGES.clear();
			CHANNELS.clear();
			COOLDOWNS.clear();
			PENDING.clear();
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
			if (entity instanceof ServerPlayer player && isEnemyHit(player, source)) {
				cancelCharge(player); // 충전 중 상대 팀에게 맞으면 취소
			}
		});
	}

	/**
	 * 스킬을 쓴다 (스킬 아이템 우클릭, 서버). 일반 스킬은 바로 발동하고, 충전 스킬은 충전을 시작한다.
	 * 충전 중이거나, 내부 쿨타임 중이거나, 지금 쓸 수 없거나, 발동에 실패하면 false.
	 */
	public static boolean begin(ServerPlayer player, SkillItem item, SkillContext context) {
		if (CHARGES.containsKey(player.getUUID()) || CHANNELS.containsKey(player.getUUID()) || coolingDown(player, item)
				|| !item.skill().canStart(player)) {
			return false;
		}
		SkillTiming timing = item.timing();
		if (timing.isChannel()) {
			return startChannel(player, item, context);
		}
		if (!timing.isCharge()) {
			return fire(player, item, context, 1.0);
		}
		Charge charge = new Charge(item, context);
		CHARGES.put(player.getUUID(), charge);
		ModEffects.applyUntilRemoved(player, ModEffects.ACTION_LOCK);
		timing.fx().start(context.level(), player);
		chargeTick(player, charge);
		return true;
	}

	/** 충전 / 유지형 스킬의 우클릭을 뗐을 때 (서버). 충전 스킬은 지금 충전 정도로 발동하고, 유지형 스킬은 끝난다. */
	public static void release(ServerPlayer player, SkillItem item) {
		Channel channel = CHANNELS.get(player.getUUID());
		if (channel != null && channel.item == item) {
			endChannel(player, channel, false);
			return;
		}
		Charge charge = CHARGES.get(player.getUUID());
		if (charge != null && charge.item == item) {
			endCharge(player, charge);
			if (SpawnZoneRules.deny(player, item.skill())) {
				return; // 이번 틱에 부활 구역에 들어와 뗐다
			}
			fire(player, item, charge.context, charge.progress());
		}
	}

	/** 충전 중이면 취소하고 바로 움직일 수 있게 한다 (발동하지 않음, 내부 쿨타임 없음). */
	public static void cancelCharge(ServerPlayer player) {
		Charge charge = CHARGES.get(player.getUUID());
		if (charge != null) {
			endCharge(player, charge);
			if (player.isUsingItem()) {
				player.stopUsingItem();
			}
		}
	}

	/** 충전을 취소하고 유지형 스킬을 끝낸 뒤 내부 쿨타임도 모두 초기화한다 (캐릭터 변경, 캐릭터 해제, 부활). */
	public static void reset(ServerPlayer player) {
		cancelCharge(player);
		interruptChannel(player);
		clearCooldownDisplay(player);
		COOLDOWNS.remove(player.getUUID());
		PENDING.remove(player.getUUID());
	}

	/** 유지 중인지. */
	public static boolean isChanneling(ServerPlayer player) {
		return CHANNELS.containsKey(player.getUUID());
	}

	/**
	 * 유지형 스킬을 지금 끊는다 (CC에 걸림, 게임 시작 이동 등). 내부 쿨타임은 지금부터 센다. 유지 중이 아니면 아무 일도 없다.
	 * CC는 {@code StatusEffectHooksMixin}이 효과가 걸리는 순간 자동으로 부른다.
	 */
	public static void interruptChannel(ServerPlayer player) {
		Channel channel = CHANNELS.get(player.getUUID());
		if (channel != null) {
			endChannel(player, channel, true);
		}
	}

	/** 자기 팀 부활 구역에 들어왔다: 충전과, 구역에서 쓸 수 없는 유지형 스킬을 끝낸다. 끝낸 것이 있으면 true. */
	public static boolean endInSpawnZone(ServerPlayer player) {
		Charge charge = CHARGES.get(player.getUUID());
		if (charge != null && !charge.item.skill().usableInSpawnZone()) {
			cancelCharge(player);
			return true;
		}
		Channel channel = CHANNELS.get(player.getUUID());
		if (channel != null && !channel.item.skill().usableInSpawnZone()) {
			endChannel(player, channel, true);
			return true;
		}
		return false;
	}

	/** 유지형 스킬을 시작한다. 스킬이 시작을 거부하거나 CC에 걸려 있으면 false. */
	private static boolean startChannel(ServerPlayer player, SkillItem item, SkillContext context) {
		if (StatusDisplay.hasCrowdControl(player) || !item.skill().use(context)) {
			return false;
		}
		Channel channel = new Channel(item, context);
		CHANNELS.put(player.getUUID(), channel);
		holdRestriction(player, item);
		ZoneCapture.interrupt(player); // 스킬을 쓰면 점령 시도에서 빠진다
		Respawns.endProtection(player); // 부활 무적 중에 스킬을 쓰면 무적이 풀린다
		item.skill().channelTick(context, 0);
		return true;
	}

	/** 유지 중 행동 제한이 없으면 건다: 이동 가능 스킬은 없음, 걷기만 가능한 스킬은 HELD_WALK, 나머지는 ACTION_LOCK (이동, 점프, 평타, 다른 스킬 불가). */
	private static void holdRestriction(ServerPlayer player, SkillItem item) {
		if (item.timing().movableWhileHeld()) {
			return;
		}
		var effect = item.timing().walkableWhileHeld() ? ModEffects.HELD_WALK : ModEffects.ACTION_LOCK;
		if (!player.hasEffect(effect)) {
			ModEffects.applyUntilRemoved(player, effect);
		}
	}

	/**
	 * 유지를 끝낸다: 스킬 정리, 행동 제한 해제, 내부 쿨타임 시작.
	 *
	 * @param stopUsing 아이템 사용 상태도 끝낼지 (떼서 끝날 때는 이미 끝나는 중이라 false)
	 */
	private static void endChannel(ServerPlayer player, Channel channel, boolean stopUsing) {
		CHANNELS.remove(player.getUUID());
		channel.item.skill().channelEnd(player, !stopUsing);
		player.removeEffect(ModEffects.ACTION_LOCK);
		player.removeEffect(ModEffects.HELD_WALK);
		startCooldown(player, channel.item);
		if (stopUsing && player.isUsingItem()) {
			player.stopUsingItem();
		}
	}

	private static void forget(ServerPlayer player) {
		Channel channel = CHANNELS.remove(player.getUUID());
		if (channel != null) {
			channel.item.skill().channelEnd(player, false);
		}
		CHARGES.remove(player.getUUID());
		COOLDOWNS.remove(player.getUUID());
		PENDING.remove(player.getUUID());
	}

	private static void tick(MinecraftServer server) {
		// 유지형 스킬
		for (Map.Entry<UUID, Channel> entry : List.copyOf(CHANNELS.entrySet())) {
			Channel channel = entry.getValue();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null) {
				CHANNELS.remove(entry.getKey());
				continue;
			}
			if (!player.isAlive() || player.level() != channel.context.level()
					|| !player.isUsingItem() || player.getUseItem().getItem() != channel.item) {
				endChannel(player, channel, true); // 죽음, 차원 이동, 떼지 않고 사용이 끊김 (다른 칸으로 바꿈 등)
				continue;
			}
			holdRestriction(player, channel.item); // 우유 등으로 지워져도 다시 건다
			channel.age++;
			channel.item.skill().channelTick(channel.context, channel.age);
		}

		Iterator<Map.Entry<UUID, Charge>> it = CHARGES.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Charge> entry = it.next();
			Charge charge = entry.getValue();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null) {
				it.remove();
				continue;
			}
			if (!player.isAlive() || player.level() != charge.context.level()
					|| !player.isUsingItem() || player.getUseItem().getItem() != charge.item) {
				// 죽음, 차원 이동, 떼지 않고 사용이 끊김 (다른 칸으로 바꿈 등): 취소
				it.remove();
				charge.item.skill().endPreview(player);
				player.removeEffect(ModEffects.ACTION_LOCK);
				continue;
			}
			if (!player.hasEffect(ModEffects.ACTION_LOCK)) {
				ModEffects.applyUntilRemoved(player, ModEffects.ACTION_LOCK); // 우유 등으로 지워져도 다시 건다
			}
			charge.age++;
			chargeTick(player, charge);
		}

		// 동작이 끝난 충전 스킬의 내부 쿨타임 시작
		Iterator<Map.Entry<UUID, Set<SkillItem>>> pending = PENDING.entrySet().iterator();
		while (pending.hasNext()) {
			Map.Entry<UUID, Set<SkillItem>> entry = pending.next();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null) {
				pending.remove();
				continue;
			}
			entry.getValue().removeIf(item -> {
				if (player.isAlive() && item.skill().busy(player)) {
					return false;
				}
				if (!item.skill().takeCancelled(player)) {
					startCooldown(player, item); // 취소로 끝난 동작은 내부 쿨타임 없음
				}
				return true;
			});
			if (entry.getValue().isEmpty()) {
				pending.remove();
			}
		}
	}

	private static void chargeTick(ServerPlayer player, Charge charge) {
		double progress = charge.progress();
		boolean justFull = !charge.full && progress >= 1.0;
		if (justFull) {
			charge.full = true;
		}
		charge.item.timing().fx().chargeTick(charge.context.level(), player, charge.age, progress, justFull);
		charge.item.skill().preview(charge.context.withCharge(progress));
	}

	/** 충전 상태를 끝낸다: 미리보기를 지우고 행동 불가를 푼다. */
	private static void endCharge(ServerPlayer player, Charge charge) {
		CHARGES.remove(player.getUUID());
		charge.item.skill().endPreview(player);
		player.removeEffect(ModEffects.ACTION_LOCK);
	}

	/** 스킬을 발동한다. 발동했으면 내부 쿨타임을 건다 (충전 스킬, cooldownAfterAction 스킬은 동작이 끝난 뒤). */
	private static boolean fire(ServerPlayer player, SkillItem item, SkillContext context, double charge) {
		if (!item.skill().use(context.withCharge(charge))) {
			return false; // 발동 실패: 내부 쿨타임 없음
		}
		ZoneCapture.interrupt(player); // 스킬을 쓰면 점령 시도에서 빠진다
		Respawns.endProtection(player); // 부활 무적 중에 스킬을 쓰면 무적이 풀린다
		if ((item.timing().isCharge() || item.skill().cooldownAfterAction()) && item.skill().busy(player)) {
			PENDING.computeIfAbsent(player.getUUID(), id -> new HashSet<>()).add(item);
		} else {
			startCooldown(player, item);
		}
		return true;
	}

	/** 내부 쿨타임 중이라 아직 이 스킬을 쓸 수 없는지 (충전 스킬의 동작이 아직 진행 중인 것도 포함). */
	private static boolean coolingDown(ServerPlayer player, SkillItem item) {
		Set<SkillItem> pending = PENDING.get(player.getUUID());
		if (pending != null && pending.contains(item)) {
			return true;
		}
		Map<SkillItem, Integer> readyAt = COOLDOWNS.get(player.getUUID());
		Integer tick = readyAt == null ? null : readyAt.get(item);
		return tick != null && player.level().getServer().getTickCount() < tick;
	}

	/** 내부 쿨타임을 지금부터 돌린다. 다른 스킬이 이 스킬을 쓴 것과 같게 할 때도 쓴다 (집중 돌파 착륙 → 태세 변화). */
	public static void startCooldown(ServerPlayer player, SkillItem item) {
		int ticks = item.timing().internalCooldownTicks();
		Map<SkillItem, Integer> readyAt = COOLDOWNS.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
		if (ticks <= 0) {
			readyAt.remove(item);
			return;
		}
		readyAt.put(item, player.level().getServer().getTickCount() + ticks);
		// 1초 이상이면 핫바 아이템 위에 바닐라 아이템 쿨타임처럼 표시한다 (판정은 위의 내부 쿨타임)
		if (item.timing().internalCooldownSeconds() >= SkillTiming.COOLDOWN_DISPLAY_SECONDS) {
			player.getCooldowns().addCooldown(BuiltInRegistries.ITEM.getKey(item), ticks);
		}
	}

	/**
	 * 돌고 있는 내부 쿨타임을 줄인다: 서버 틱 readyTick에 다시 쓸 수 있게 하고 핫바 표시를 지운다 (백루검 방어 성공 등).
	 * 쿨타임이 없거나 이미 더 빨리 끝나면 그대로 둔다.
	 */
	public static void shortenCooldown(ServerPlayer player, SkillItem item, int readyTick) {
		Map<SkillItem, Integer> readyAt = COOLDOWNS.get(player.getUUID());
		Integer current = readyAt == null ? null : readyAt.get(item);
		if (current != null && current > readyTick) {
			readyAt.put(item, readyTick);
			player.getCooldowns().removeCooldown(BuiltInRegistries.ITEM.getKey(item));
		}
	}

	/** 핫바 쿨타임 표시를 모두 지운다 (내부 쿨타임을 초기화할 때). */
	private static void clearCooldownDisplay(ServerPlayer player) {
		Map<SkillItem, Integer> readyAt = COOLDOWNS.get(player.getUUID());
		if (readyAt == null) {
			return;
		}
		for (SkillItem item : readyAt.keySet()) {
			player.getCooldowns().removeCooldown(BuiltInRegistries.ITEM.getKey(item));
		}
	}

	/** 이동 스킬을 충전 중이면 취소한다 (속박에 걸렸을 때). */
	public static void cancelMovementCharge(ServerPlayer player) {
		Charge charge = CHARGES.get(player.getUUID());
		if (charge != null && charge.item.timing().movementSkill()) {
			cancelCharge(player);
		}
	}

	/** 같은 팀이 아닌 다른 생명체(플레이어, 몹, 그 투사체)에게 맞았는지. */
	private static boolean isEnemyHit(ServerPlayer player, DamageSource source) {
		Entity attacker = source.getEntity();
		return attacker != null && attacker != player && !Relations.isAlly(player, attacker);
	}
}

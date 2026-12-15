package com.touhoumod.skill;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.item.SkillItem;
import com.touhoumod.respawn.Respawns;
import com.touhoumod.team.Teams;
import com.touhoumod.zone.ZoneCapture;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 궁극기가 아닌 스킬의 공통 시전 진행: 선딜(충전) → 발동 → 동작(돌진, 방어 자세 등) → 후딜.
 * 스킬마다 정하는 것은 {@link SkillTiming}(일반/충전, 선딜, 후딜)뿐이다.
 *
 * <ul>
 *   <li>시전이 시작되면 끝날 때까지 행동 불가({@link ModEffects#ACTION_LOCK}):
 *       이동, 점프, 평타, 다른 스킬 불가. 시야는 돌릴 수 있다.</li>
 *   <li>선딜(충전) 중 상대 팀(같은 팀이 아닌 다른 생명체)에게 데미지를 받으면 취소되고 바로 움직일 수 있다.
 *       후딜 중에는 맞아도 끊기지 않는다.</li>
 *   <li>충전 스킬은 우클릭을 떼는 순간({@link #release}) 발동한다. 다른 칸으로 바꾸는 등 떼지 않고 사용이 끊기면 취소.</li>
 *   <li>발동에 실패하면(예: 바로 앞이 막힌 돌진) 후딜 없이 끝난다.</li>
 *   <li>스킬을 발동하면 점령 시도에서 빠지고 부활 무적이 풀린다.</li>
 * </ul>
 */
public final class SkillCasts {
	private enum Phase {
		/** 일반 스킬 선딜 */
		STARTUP,
		/** 충전 스킬 충전 중 (= 선딜) */
		CHARGING,
		/** 발동한 동작이 진행 중 (돌진 이동, 방어 자세 등). 끝나면 후딜 */
		ACTIVE,
		/** 후딜 */
		RECOVERY
	}

	private static final class Cast {
		final SkillItem item;
		final Skill skill;
		final SkillTiming timing;
		final SkillContext context;
		Phase phase;
		int age;
		boolean full;

		Cast(SkillItem item, SkillContext context) {
			this.item = item;
			this.skill = item.skill();
			this.timing = item.timing();
			this.context = context;
		}

		/** 충전 정도 (0~1). 최대 충전 시간이 0이면 바로 1. */
		double chargeProgress() {
			int full = timing.fullChargeTicks();
			return full <= 0 ? 1.0 : Math.min(1.0, (double) age / full);
		}

		boolean cancellable() {
			return phase == Phase.STARTUP || phase == Phase.CHARGING;
		}
	}

	private static final Map<UUID, Cast> CASTS = new HashMap<>();

	private SkillCasts() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(SkillCasts::tick);
		ServerPlayerEvents.LEAVE.register(player -> CASTS.remove(player.getUUID()));
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			CASTS.remove(oldPlayer.getUUID());
			newPlayer.removeEffect(ModEffects.ACTION_LOCK);
		});
		// 시전 도중 서버가 꺼졌던 경우를 대비해 접속 시 행동 불가를 푼다 (효과는 저장되므로).
		ServerPlayerEvents.JOIN.register(player -> player.removeEffect(ModEffects.ACTION_LOCK));
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				cancel(player);
			}
			CASTS.clear();
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
			if (entity instanceof ServerPlayer player && isEnemyHit(player, source)) {
				Cast cast = CASTS.get(player.getUUID());
				if (cast != null && cast.cancellable()) {
					cancel(player);
				}
			}
		});
	}

	/** 선딜, 충전, 동작, 후딜 중 하나인지. */
	public static boolean isCasting(ServerPlayer player) {
		return CASTS.containsKey(player.getUUID());
	}

	/**
	 * 스킬 시전을 시작한다 (스킬 아이템 우클릭, 서버). 이미 시전 중이거나 지금 시작할 수 없으면 false.
	 * 선딜이 0인 일반 스킬은 바로 발동한다.
	 */
	public static boolean begin(ServerPlayer player, SkillItem item, SkillContext context) {
		if (CASTS.containsKey(player.getUUID()) || !item.skill().canStart(player)) {
			return false;
		}
		Cast cast = new Cast(item, context);
		CASTS.put(player.getUUID(), cast);
		ModEffects.applyUntilRemoved(player, ModEffects.ACTION_LOCK);

		if (cast.timing.isCharge()) {
			cast.phase = Phase.CHARGING;
			cast.timing.fx().start(context.level(), player);
			chargeTick(player, cast);
		} else if (cast.timing.startupTicks() <= 0) {
			fire(player, cast, 1.0);
		} else {
			cast.phase = Phase.STARTUP;
			cast.timing.fx().start(context.level(), player);
			cast.timing.fx().startupTick(context.level(), player, 0, cast.timing.startupTicks());
		}
		return true;
	}

	/** 충전 스킬의 우클릭을 뗐을 때 (서버). 지금 충전 정도로 발동한다. */
	public static void release(ServerPlayer player, SkillItem item) {
		Cast cast = CASTS.get(player.getUUID());
		if (cast != null && cast.phase == Phase.CHARGING && cast.item == item) {
			fire(player, cast, cast.chargeProgress());
		}
	}

	/** 진행 중인 시전을 없애고 바로 움직일 수 있게 한다 (캐릭터 변경, 부활, 선딜 중 피격 등). */
	public static void cancel(ServerPlayer player) {
		Cast cast = CASTS.remove(player.getUUID());
		if (cast == null) {
			return;
		}
		if (cast.phase == Phase.CHARGING) {
			cast.skill.endPreview(player);
			if (player.isUsingItem()) {
				player.stopUsingItem();
			}
		}
		player.removeEffect(ModEffects.ACTION_LOCK);
	}

	private static void tick(MinecraftServer server) {
		Iterator<Map.Entry<UUID, Cast>> it = CASTS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Cast> entry = it.next();
			Cast cast = entry.getValue();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null) {
				it.remove();
				continue;
			}
			if (!player.isAlive() || player.level() != cast.context.level()) {
				it.remove();
				if (cast.phase == Phase.CHARGING) {
					cast.skill.endPreview(player);
				}
				player.removeEffect(ModEffects.ACTION_LOCK);
				continue;
			}
			if (!player.hasEffect(ModEffects.ACTION_LOCK)) {
				ModEffects.applyUntilRemoved(player, ModEffects.ACTION_LOCK); // 우유 등으로 지워져도 다시 건다
			}
			boolean done = switch (cast.phase) {
				case STARTUP -> {
					cast.age++;
					if (cast.age >= cast.timing.startupTicks()) {
						yield fire(player, cast, 1.0);
					}
					cast.timing.fx().startupTick(cast.context.level(), player, cast.age, cast.timing.startupTicks());
					yield false;
				}
				case CHARGING -> {
					if (!player.isUsingItem() || player.getUseItem().getItem() != cast.item) {
						// 떼지 않고 사용이 끊김 (다른 칸으로 바꿈 등): 취소
						cast.skill.endPreview(player);
						yield true;
					}
					cast.age++;
					chargeTick(player, cast);
					yield false;
				}
				case ACTIVE -> afterAction(player, cast);
				case RECOVERY -> {
					cast.age++;
					yield cast.age >= cast.timing.recoveryTicks();
				}
			};
			if (done) {
				it.remove();
				player.removeEffect(ModEffects.ACTION_LOCK);
			}
		}
	}

	private static void chargeTick(ServerPlayer player, Cast cast) {
		double progress = cast.chargeProgress();
		boolean justFull = !cast.full && progress >= 1.0;
		if (justFull) {
			cast.full = true;
		}
		cast.timing.fx().chargeTick(cast.context.level(), player, cast.age, progress, justFull);
		cast.skill.preview(cast.context.withCharge(progress));
	}

	/**
	 * 스킬을 발동한다. 시전이 바로 끝나면 true (발동 실패, 또는 동작과 후딜이 모두 없음).
	 * {@link #begin}이나 {@link #release}에서 불렸을 때는 시전 목록에서 직접 지운다.
	 */
	private static boolean fire(ServerPlayer player, Cast cast, double charge) {
		boolean fromTick = cast.phase == Phase.STARTUP;
		if (cast.phase == Phase.CHARGING) {
			cast.skill.endPreview(player);
		}
		cast.phase = Phase.ACTIVE;
		boolean activated = cast.skill.use(cast.context.withCharge(charge));
		boolean done;
		if (activated) {
			ZoneCapture.interrupt(player); // 스킬을 쓰면 점령 시도에서 빠진다
			Respawns.endProtection(player); // 부활 무적 중에 스킬을 쓰면 무적이 풀린다
			done = afterAction(player, cast);
		} else {
			done = true; // 발동 실패: 후딜 없이 끝
		}
		if (done && !fromTick) {
			CASTS.remove(player.getUUID());
			player.removeEffect(ModEffects.ACTION_LOCK);
		}
		return done;
	}

	/** 동작 중이면 그대로, 동작이 끝났으면 후딜을 시작한다. 후딜이 0이면 바로 끝 (true). */
	private static boolean afterAction(ServerPlayer player, Cast cast) {
		if (cast.skill.busy(player)) {
			return false;
		}
		cast.phase = Phase.RECOVERY;
		cast.age = 0;
		return cast.timing.recoveryTicks() <= 0;
	}

	/** 같은 팀이 아닌 다른 생명체(플레이어, 몹, 그 투사체)에게 맞았는지. */
	private static boolean isEnemyHit(ServerPlayer player, DamageSource source) {
		Entity attacker = source.getEntity();
		return attacker != null && attacker != player && !Teams.allied(player, attacker);
	}
}

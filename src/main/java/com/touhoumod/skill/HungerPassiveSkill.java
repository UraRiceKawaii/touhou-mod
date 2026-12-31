package com.touhoumod.skill;

import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.PlayerCharacterData;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.item.SkillItem;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.network.BurstCastPayload;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.skill.fx.BurstVisual;
import com.touhoumod.skill.fx.DodgeVisual;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.team.Relations;
import com.touhoumod.TouhouMod;
import com.touhoumod.util.Ticks;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 배고플 땐 말 걸지 마 (패시브). 이 스킬이 있는 캐릭터를 고른 동안 들고 있지 않아도 항상 적용된다. 우클릭은 아무 일도 없다.
 *
 * <ul>
 *   <li><b>회피</b>: 적(같은 팀이 아닌 플레이어, 몹)의 공격마다 dodgeChance 확률로 데미지를 받지 않는다. 데미지에 딸린 넉백도 없고
 *       맞은 것으로 치지 않아 점령이 끊기지 않는다. 스킬이 따로 거는 CC와 강제 이동은 그대로 걸린다.</li>
 *   <li><b>분노</b>: 이 플레이어가 주는 모든 데미지 × (1 + 잃은 체력 / 최대 체력). 데미지가 들어가는 순간의 체력으로,
 *       상대의 데미지 감소보다 먼저 곱한다 ({@code mixin/GuardDamageMixin}).</li>
 *   <li><b>불사</b>: 적의 공격으로 데미지를 받은 결과 체력이 undyingThreshold 이하가 되면 (죽을 데미지 포함)
 *       undyingSeconds 동안 체력이 1 아래로 내려가지 않는다. /kill, 허공처럼 무적을 뚫는 데미지로는 죽는다.
 *       부활 보호, 즉시 부활보다 먼저 확인한다 ({@link #BEFORE_RESPAWN}).</li>
 *   <li>불사 쿨타임은 공통 규칙의 예외: 죽음, 부활, 캐릭터 변경, 재접속으로 초기화되지 않고 게임이 시작될 때만 초기화된다.</li>
 * </ul>
 */
public final class HungerPassiveSkill implements Skill {
	/**
	 * 수치.
	 *
	 * @param dodgeChance             회피 확률 (0~1)
	 * @param rageBonus               체력을 모두 잃었을 때 늘어나는 데미지 비율 (1.0 = 최대 2배)
	 * @param undyingThreshold        불사가 발동하는 체력 비율 (이하)
	 * @param undyingSeconds          불사 시간 (초)
	 * @param undyingCooldownSeconds  불사 쿨타임 (초, 발동한 순간부터)
	 */
	public record Stats(double dodgeChance, double rageBonus, double undyingThreshold, double undyingSeconds,
			double undyingCooldownSeconds) {
	}

	/**
	 * 이펙트.
	 *
	 * @param dodge        회피한 순간의 모습
	 * @param dodgeSound   회피 소리
	 * @param shockwave    불사가 발동하는 순간 퍼지는 충격파
	 * @param undyingSound 불사 발동 소리
	 */
	public record Effects(DodgeVisual dodge, SoundLayers dodgeSound, BurstVisual shockwave, SoundLayers undyingSound) {
	}

	/** 즉시 부활, 부활 보호({@code Respawns})보다 먼저 실행되는 단계. */
	private static final Identifier BEFORE_RESPAWN = TouhouMod.id("before_respawn");
	/** 불사 중 체력 하한. */
	private static final float MIN_HEALTH = 1.0f;

	/** 불사를 다시 쓸 수 있게 되는 서버 틱. 죽거나 나가도 지우지 않는다. */
	private static final Map<UUID, Integer> UNDYING_READY_AT = new HashMap<>();

	private final Stats stats;
	private final Effects fx;

	public HungerPassiveSkill(Stats stats, Effects fx) {
		this.stats = stats;
		this.fx = fx;
		FxVisual.register(fx.dodge());
		FxVisual.register(fx.shockwave());
	}

	/** 무적, 보호 같은 다른 ALLOW_DAMAGE 규칙이 먼저 막도록 모드 초기화의 마지막에 부른다. */
	public static void register() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (!(entity instanceof ServerPlayer player) || amount <= 0.0f || !isEnemyAttack(player, source)) {
				return true;
			}
			HungerPassiveSkill passive = of(player);
			return passive == null || !passive.tryDodge(player);
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, taken, blocked) -> {
			if (entity instanceof ServerPlayer player && taken > 0.0f && isEnemyAttack(player, source)) {
				HungerPassiveSkill passive = of(player);
				if (passive != null
						&& player.getHealth() <= player.getMaxHealth() * passive.stats.undyingThreshold() + 1.0E-4) {
					passive.tryUndying(player);
				}
			}
		});
		ServerLivingEntityEvents.ALLOW_DEATH.addPhaseOrdering(BEFORE_RESPAWN, Event.DEFAULT_PHASE);
		ServerLivingEntityEvents.ALLOW_DEATH.register(BEFORE_RESPAWN, (entity, source, amount) ->
				!(entity instanceof ServerPlayer player) || !survive(player, source));

		MatchEvents.STARTED.register(HungerPassiveSkill::resetCooldowns);
		// 새 플레이어 객체에는 핫바 쿨타임 표시가 없으므로 남은 만큼 다시 보여 준다
		ServerPlayerEvents.JOIN.register(HungerPassiveSkill::showCooldown);
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> showCooldown(newPlayer));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> UNDYING_READY_AT.clear());
	}

	/** 이 플레이어가 고른 캐릭터의 패시브. 없으면 null. */
	public static HungerPassiveSkill of(Player player) {
		CharacterDefinition character = PlayerCharacterData.get(player);
		if (character != null) {
			for (CharacterDefinition.SkillSpec spec : character.skillSpecs()) {
				if (spec.skill() instanceof HungerPassiveSkill passive) {
					return passive;
				}
			}
		}
		return null;
	}

	@Override
	public boolean isPassive() {
		return true;
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(stats.dodgeChance() * 100.0, 1.0 + stats.rageBonus(), stats.undyingThreshold() * 100.0,
				stats.undyingSeconds(), stats.undyingCooldownSeconds());
	}

	@Override
	public boolean use(SkillContext context) {
		return false;
	}

	// ---------- 회피 ----------

	private boolean tryDodge(ServerPlayer player) {
		if (player.getRandom().nextDouble() >= stats.dodgeChance()) {
			return false;
		}
		ModNetworking.sendAround(player.level(), player.position(), new BurstCastPayload(ModNetworking.nextCastId(),
				player.getId(), fx.dodge().id(), player.position(), player.getBbHeight()));
		fx.dodgeSound().play(player.level(), player.position());
		return true;
	}

	// ---------- 분노 ----------

	/** 공격자가 이 패시브를 가졌으면 지금 체력에 따른 배율을 곱한 데미지. 아니면 그대로. */
	public static float applyRage(DamageSource source, float amount) {
		if (!(source.getEntity() instanceof ServerPlayer attacker)) {
			return amount;
		}
		return (float) (amount * rageMultiplier(attacker));
	}

	/** 지금 체력에 따라 이 플레이어가 주는 데미지에 곱해지는 배율 (패시브가 없으면 1). 클라이언트에서는 본인에게만 쓸 수 있다. */
	public static double rageMultiplier(Player player) {
		HungerPassiveSkill passive = of(player);
		if (passive == null) {
			return 1.0;
		}
		double lost = 1.0 - Math.max(0.0, Math.min(1.0, player.getHealth() / player.getMaxHealth()));
		return 1.0 + passive.stats.rageBonus() * lost;
	}

	// ---------- 불사 ----------

	/** 죽을 데미지를 받았다. 불사 중이거나 지금 발동하면 체력 1로 살아남고 true. */
	private static boolean survive(ServerPlayer player, DamageSource source) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		if (player.hasEffect(ModEffects.UNDYING)) {
			player.setHealth(MIN_HEALTH);
			return true;
		}
		HungerPassiveSkill passive = of(player);
		if (passive == null || !isEnemyAttack(player, source) || passive.coolingDown(player)) {
			return false;
		}
		player.setHealth(MIN_HEALTH); // 먼저 살린다 (죽은 대상에게는 모드 효과가 걸리지 않는다)
		passive.tryUndying(player);
		return true;
	}

	private void tryUndying(ServerPlayer player) {
		if (coolingDown(player)) {
			return;
		}
		UNDYING_READY_AT.put(player.getUUID(), player.level().getServer().getTickCount()
				+ Ticks.fromSeconds(stats.undyingCooldownSeconds()));
		ModEffects.apply(player, ModEffects.UNDYING, stats.undyingSeconds());
		showCooldown(player);
		ModNetworking.sendAround(player.level(), player.position(), new BurstCastPayload(ModNetworking.nextCastId(),
				player.getId(), fx.shockwave().id(), player.position(), player.getBbHeight()));
		fx.undyingSound().play(player.level(), player.position());
	}

	private boolean coolingDown(ServerPlayer player) {
		return cooldownLeft(player) > 0;
	}

	/** 불사 쿨타임이 남은 틱 (없으면 0). */
	public static int cooldownLeft(ServerPlayer player) {
		Integer readyAt = UNDYING_READY_AT.get(player.getUUID());
		return readyAt == null ? 0 : Math.max(0, readyAt - player.level().getServer().getTickCount());
	}

	/** 핫바의 패시브 아이템 위에 남은 쿨타임을 표시한다. */
	private static void showCooldown(ServerPlayer player) {
		int left = cooldownLeft(player);
		Identifier item = passiveItem(player);
		if (left > 0 && item != null) {
			player.getCooldowns().addCooldown(item, left);
		}
	}

	private static void resetCooldowns(MinecraftServer server) {
		UNDYING_READY_AT.clear();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Identifier item = passiveItem(player);
			if (item != null) {
				player.getCooldowns().removeCooldown(item);
			}
			player.removeEffect(ModEffects.UNDYING);
		}
	}

	private static Identifier passiveItem(ServerPlayer player) {
		CharacterDefinition character = PlayerCharacterData.get(player);
		if (character != null) {
			for (SkillItem item : character.skillItems()) {
				if (item.skill() instanceof HungerPassiveSkill) {
					return BuiltInRegistries.ITEM.getKey(item);
				}
			}
		}
		return null;
	}

	/** 같은 팀이 아닌 다른 생명체(플레이어, 몹, 그 투사체)의 공격인지. 무적을 뚫는 데미지는 아니다. */
	private static boolean isEnemyAttack(ServerPlayer player, DamageSource source) {
		Entity attacker = source.getEntity();
		return attacker != null && attacker != player && !Relations.isAlly(player, attacker)
				&& !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
	}
}

package com.touhoumod.skill.tenshi;

import com.touhoumod.TouhouMod;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.PlayerCharacterData;
import com.touhoumod.character.roster.Tenshi;
import com.touhoumod.combat.Knockbacks;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.MotionGuard;
import com.touhoumod.match.MatchEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 텐시의 날씨 (비상의 검). 게임을 시작할 때 하나를 뽑아 그 판이 끝날 때까지 모든 텐시가 같이 쓴다. 게임 중이 아니면 없다.
 *
 * <ul>
 *   <li>텐시마다 지금 날씨의 표시 효과(버프창)를 매 틱 맞추고, 텐시가 아니게 되면 지운다.</li>
 *   <li>참가한 텐시가 있으면 게임 필드에도 그 날씨가 모두에게 보인다 ({@link FieldWeather}).</li>
 *   <li>어떤 아이템을 들고 있든 텐시의 <b>평타</b>에만 적용된다 ({@link #basicAttack}). 스킬과 궁극기에는 적용되지 않는다.</li>
 * </ul>
 */
public final class TenshiWeather {
	private static final Identifier CHARACTER = TouhouMod.id(Tenshi.ID);
	private static final int PARTICLE_INTERVAL = 3;

	/** 지금 날씨 (게임 중이 아니면 null). */
	private static Weather current;

	/** 지금 처리 중인 텐시의 평타 (없으면 null). */
	private static Strike strike;

	/** 평타 하나: 발동할 날씨는 때리기 전에 정하고, 부가 효과는 데미지가 실제로 들어갔을 때만 준다. */
	private static final class Strike {
		final ServerPlayer attacker;
		final Entity target;
		final Weather weather;
		boolean landed;

		Strike(ServerPlayer attacker, Entity target, Weather weather) {
			this.attacker = attacker;
			this.target = target;
			this.weather = weather;
		}
	}

	private TenshiWeather() {
	}

	public static void register() {
		MatchEvents.STARTED.register(server -> set(Weather.random(server.overworld().getRandom())));
		MatchEvents.ENDED.register((server, winner, forced) -> {
			set(null);
			tick(server); // 표시 효과도 바로 지운다
		});
		ServerTickEvents.END_SERVER_TICK.register(TenshiWeather::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			set(null);
			FieldWeather.reset();
		});
		ServerPlayerEvents.JOIN.register(FieldWeather::syncTo);
		ServerPlayerEvents.LEAVE.register(TenshiWeather::forget);
		ServerPlayerEvents.JOIN.register(TenshiWeather::removeEffects); // 효과는 저장되므로 접속하면 지금 날씨로 다시 맞춘다
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (strike != null && strike.target == entity && Knockbacks.meleeBy(strike.attacker) != null) {
				strike.landed = true;
			}
		});
	}

	public static Weather current() {
		return current;
	}

	/** 날씨를 바꾼다 (null이면 없앰). 게임 시작과 확인용 명령어가 쓴다. */
	public static void set(Weather weather) {
		current = weather;
	}

	public static boolean isTenshi(Player player) {
		CharacterDefinition character = PlayerCharacterData.get(player);
		return character != null && character.id().equals(CHARACTER);
	}

	private static void tick(MinecraftServer server) {
		FieldWeather.tick(server, current);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			boolean active = current != null && player.isAlive() && !player.isSpectator() && isTenshi(player);
			for (Weather weather : Weather.values()) {
				boolean wanted = active && weather == current;
				if (wanted != player.hasEffect(weather.effect())) {
					if (wanted) {
						ModEffects.applyUntilRemoved(player, weather.effect()); // 부활한 틱에는 걸리지 않으므로 다음 틱에 다시 건다
					} else {
						player.removeEffect(weather.effect());
					}
				}
			}
			if (active && server.getTickCount() % PARTICLE_INTERVAL == 0) {
				current.drift(player);
			}
		}
	}

	/** 캐릭터 변경, 해제, 나감: 날씨 표시, 세워 둔 기둥, 시전 중인 궁극기를 모두 정리한다. */
	public static void forget(ServerPlayer player) {
		removeEffects(player);
		KeystonePillars.removeOf(player);
		RiftBeamSkill.cancel(player);
	}

	private static void removeEffects(ServerPlayer player) {
		for (Weather weather : Weather.values()) {
			player.removeEffect(weather.effect());
		}
	}

	// ===================== 평타 =====================

	/** 평타 하나를 처리한다 ({@code BasicAttackServerMixin}). 텐시가 아니거나 날씨가 없으면 그대로. */
	public static void basicAttack(ServerPlayer attacker, Entity target, Runnable attack) {
		if (current == null || !isTenshi(attacker)) {
			attack.run();
			return;
		}
		Strike now = new Strike(attacker, target, current.roll(attacker.getRandom()));
		if (now.weather == Weather.SNOW && target instanceof LivingEntity living
				&& MotionGuard.canAffect(living)) {
			// 달리던 관성을 없앤다 (넉백은 이 뒤에 더해지므로 그대로 받는다)
			Vec3 motion = living.getDeltaMovement();
			living.setDeltaMovement(motion.x * ModEffects.SNOW_SLOW_MULTIPLIER, motion.y,
					motion.z * ModEffects.SNOW_SLOW_MULTIPLIER);
		}
		Strike previous = strike;
		strike = now;
		try {
			attack.run();
		} finally {
			strike = previous;
		}
		if (!now.landed || !(target instanceof LivingEntity living)) {
			return;
		}
		now.weather.burst(attacker, living);
		// 그 평타로 죽어 부활한 대상에게는 걸리지 않는다 (StatusEffectHooksMixin)
		switch (now.weather) {
			case DUST -> ModEffects.apply(living, ModEffects.DUST_BLIND, Tenshi.DUST_SECONDS);
			case SNOW -> ModEffects.apply(living, ModEffects.SNOW_SLOW, Tenshi.SNOW_SECONDS);
			default -> {
			}
		}
	}

	/** 쾌청: 지금 처리 중인 텐시의 평타면 늘어난 데미지 ({@code GuardDamageMixin}). */
	public static float boost(LivingEntity target, DamageSource source, float amount) {
		return strike != null && strike.weather == Weather.CLEAR && strike.target == target
				&& source.getEntity() == strike.attacker && Knockbacks.meleeBy(strike.attacker) != null
				? amount * Tenshi.CLEAR_DAMAGE : amount;
	}

	/**
	 * 장마: 맞은 대상의 움직임이 대상에게 보내지기 직전에, 1m 더 밀려날 속도를 더한다 ({@code MeleeKnockbackMixin}).
	 *
	 * @param extra 이어서 들어갈 추가 넉백 세기. 0보다 크면 바닐라가 지금 속도를 반으로 줄이므로 두 배로 더해 둔다
	 */
	public static void beforeExtraKnockback(Entity target, float extra) {
		if (strike == null || !strike.landed || strike.weather != Weather.RAIN || strike.target != target
				|| !(target instanceof LivingEntity living) || !MotionGuard.canCrowdControl(living)) {
			return;
		}
		double resistance = living.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
		Vec3 away = living.position().subtract(strike.attacker.position()).multiply(1.0, 0.0, 1.0);
		if (away.lengthSqr() < 1.0E-6) {
			away = Vec3.directionFromRotation(0.0f, strike.attacker.getYRot());
		}
		if (resistance >= 1.0) {
			return;
		}
		Vec3 motion = living.getDeltaMovement();
		double rise = extra > 0.0f && living.onGround() ? 0.4 : motion.y;
		double speed = Tenshi.RAIN_PUSH / slideDistance(rise, living.onGround()) * (1.0 - resistance);
		living.setDeltaMovement(motion.add(away.normalize().scale(extra > 0.0f ? speed * 2.0 : speed)));
		living.syncVelocity = true;
	}

	/** 수평 속도 1로 밀렸을 때 미끄러져 가는 거리 (블록): 공중에서는 바닐라 공기 저항, 땅에서는 보통 블록의 마찰. */
	private static double slideDistance(double rise, boolean onGround) {
		double distance = 0.0;
		double speed = 1.0;
		double height = 0.0;
		double vertical = rise;
		boolean ground = onGround; // 땅에서 밀려 떠오르는 첫 틱에도 땅의 마찰이 적용된다 (바닐라)
		for (int i = 0; i < 40; i++) {
			distance += speed;
			height = Math.max(0.0, height + vertical);
			speed *= ground ? 0.6 * 0.91 : 0.91;
			ground = height <= 0.0;
			vertical = ground ? 0.0 : (vertical - 0.08) * 0.98;
		}
		return distance;
	}
}

package com.touhoumod.event;

import com.touhoumod.team.Relations;
import com.touhoumod.team.Teams;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

/**
 * 플레이어가 공격자(플레이어, 몹, 그 투사체 주인)에게 맞았을 때의 공통 이벤트. 평타, 스킬, 궁극기, 투사체, 범위 공격 모두.
 *
 * <p>Fabric의 {@code AFTER_DAMAGE}는 데미지가 실제로 들어갔을 때만 불린다. 바닐라는 맞은 뒤 0.5초 동안(무적 시간)
 * 그보다 약한 데미지를 아예 무시하고 일찍 끝내므로, 그동안 맞은 몹의 공격에는 {@code AFTER_DAMAGE}가 오지 않는다
 * (플레이어의 공격은 무적 시간을 무시한다: {@code mixin/PlayerAttackCooldownMixin}).
 * 이 이벤트는 무적 시간에 무시된 공격도 "맞음"으로 알린다 ({@code mixin/EnemyHitMixin}, hurtServer가 끝날 때).
 * 부활 보호, 부활 지역 등으로 공격 자체가 막힌 경우와 무적(크리에이티브 등)인 경우는 알리지 않는다.
 * 같은 팀끼리의 공격, 자기 자신의 공격도 알리지 않는다.
 */
public final class EnemyHits {
	@FunctionalInterface
	public interface Listener {
		/** victim이 attacker(같은 팀이 아닌 생명체 또는 그 투사체의 주인)에게 맞았다. */
		void onHit(ServerPlayer victim, Entity attacker, DamageSource source);
	}

	public static final Event<Listener> EVENT = EventFactory.createArrayBacked(Listener.class,
			listeners -> (victim, attacker, source) -> {
				for (Listener listener : listeners) {
					listener.onHit(victim, attacker, source);
				}
			});

	private EnemyHits() {
	}

	/** hurtServer가 (막히지 않고) 끝났을 때 EnemyHitMixin이 부른다. */
	public static void onHurt(ServerPlayer victim, ServerLevel level, DamageSource source, float amount) {
		Entity attacker = source.getEntity();
		if (attacker == null || attacker == victim || amount <= 0.0f || Relations.isAlly(victim, attacker)
				|| victim.isInvulnerableTo(level, source)) {
			return;
		}
		EVENT.invoker().onHit(victim, attacker, source);
	}
}

package com.touhoumod.effect;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * 몸이 사라진 상태({@link ModEffects#HIDDEN_BODY})와 대상으로 잡히지 않는 상태({@link ModEffects#UNTARGETABLE})의 판정.
 *
 * <ul>
 *   <li>몸 숨김: 몸, 아이템, 이름표, 파티클, 발소리, 위치 표시 바가 본인, 같은 팀, 관전자를 포함해 모두에게 보이지 않고,
 *       다른 엔티티와 부딪히지 않고, 가리킬 수 없다 ({@code HiddenBodyMixin}, 클라이언트 {@code InvisibleClient}).</li>
 *   <li>대상 제외: 적의 스킬과 궁극기가 대상으로 잡지 않고 ({@code SkillTargets.isValidTarget}), 거점 위에 있는 것으로 치지 않는다.</li>
 * </ul>
 * 다른 플레이어의 효과는 클라이언트에 오지 않으므로, 클라이언트는 {@link StatusMarkers}가 보낸 목록으로 판정한다 ({@link #setClient}).
 */
public final class HiddenBodies {
	/** 클라이언트 월드의 엔티티 판정. */
	public interface ClientLookup {
		boolean has(LivingEntity entity, boolean hidden);
	}

	private static ClientLookup client = (entity, hidden) -> false;

	private HiddenBodies() {
	}

	public static void setClient(ClientLookup lookup) {
		client = lookup;
	}

	/** 몸이 사라진 상태인지. */
	public static boolean hidden(Entity entity) {
		return entity instanceof LivingEntity living && (living.hasEffect(ModEffects.HIDDEN_BODY)
				|| living.level().isClientSide() && client.has(living, true));
	}

	/** 적의 대상으로 잡히지 않고 거점에 없는 것으로 치는 상태인지. */
	public static boolean untargetable(Entity entity) {
		return entity instanceof LivingEntity living && (living.hasEffect(ModEffects.UNTARGETABLE)
				|| living.level().isClientSide() && client.has(living, false));
	}

	/** 풀 때까지({@link #show}) 몸을 숨긴다. */
	public static void hide(ServerPlayer player) {
		ModEffects.applyUntilRemoved(player, ModEffects.HIDDEN_BODY);
		Invisibility.refreshWaypoint(player);
	}

	public static void show(ServerPlayer player) {
		if (player.removeEffect(ModEffects.HIDDEN_BODY)) {
			Invisibility.refreshWaypoint(player);
		}
	}
}

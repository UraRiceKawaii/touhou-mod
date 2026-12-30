package com.touhoumod.effect;

import com.touhoumod.respawn.DeathCleanup;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 아이템 잠금({@link ModEffects#ITEM_LOCK})을 이유별로 건다. 이유가 하나라도 남아 있으면 잠겨 있고, 모두 풀리면 풀린다.
 * (예: 발포 중독증이 끝나는 순간 장전이 시작되면 잠금이 끊기지 않고 이어진다.)
 *
 * <p>잠금 중 막는 것: 핫바 칸 바꾸기(서버 {@code mixin/ItemLockServerMixin}, 클라이언트 {@code InventoryLockMixin}),
 * 손 바꾸기(F), 인벤토리 칸 클릭. 버리기(Q)는 스킬 아이템이라 원래 막혀 있다.
 * 죽으면 공통 사망 정리에서 효과와 이유가 모두 지워진다.
 */
public final class ItemLocks {
	private static final Map<UUID, Set<String>> REASONS = new HashMap<>();

	private ItemLocks() {
	}

	public static void register() {
		DeathCleanup.EVENT.register(entity -> {
			if (entity instanceof ServerPlayer player) {
				REASONS.remove(player.getUUID()); // 효과는 사망 정리가 지운다
			}
		});
		ServerPlayerEvents.LEAVE.register(player -> REASONS.remove(player.getUUID()));
		// 잠긴 채 나갔다 들어오면 효과만 남아 있을 수 있다 (효과는 저장되므로)
		ServerPlayerEvents.JOIN.register(player -> player.removeEffect(ModEffects.ITEM_LOCK));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> REASONS.clear());
	}

	/** 이유 하나로 잠그거나 푼다. */
	public static void set(ServerPlayer player, String reason, boolean locked) {
		Set<String> reasons = REASONS.computeIfAbsent(player.getUUID(), id -> new HashSet<>());
		if (locked) {
			reasons.add(reason);
		} else {
			reasons.remove(reason);
		}
		if (reasons.isEmpty()) {
			REASONS.remove(player.getUUID());
			player.removeEffect(ModEffects.ITEM_LOCK);
		} else if (!player.hasEffect(ModEffects.ITEM_LOCK)) {
			ModEffects.applyUntilRemoved(player, ModEffects.ITEM_LOCK);
		}
	}

	/** 모든 이유를 지우고 잠금을 푼다 (캐릭터 변경, 해제). */
	public static void clear(ServerPlayer player) {
		REASONS.remove(player.getUUID());
		player.removeEffect(ModEffects.ITEM_LOCK);
	}

	/** 잠기지 않았을 때 손에 든 칸을 바꾸고 클라이언트에 알린다 (잠금을 걸기 전에 부를 것). */
	public static void selectSlot(ServerPlayer player, int slot) {
		if (player.getInventory().getSelectedSlot() != slot) {
			if (player.isUsingItem()) {
				player.stopUsingItem();
			}
			player.getInventory().setSelectedSlot(slot);
			player.connection.send(new ClientboundSetHeldSlotPacket(slot));
		}
	}

	public static boolean isLocked(net.minecraft.world.entity.player.Player player) {
		return player.hasEffect(ModEffects.ITEM_LOCK);
	}
}

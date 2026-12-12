package com.touhoumod.event;

import com.touhoumod.character.CharacterManager;
import com.touhoumod.item.SkillItem;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

public final class ModEvents {
	private ModEvents() {
	}

	public static void register() {
		// 평타 배율 0인 스킬 아이템은 좌클릭 공격이 엔티티에 아예 들어가지 않는다.
		// 클라이언트와 서버 양쪽에서 호출되며, 클라이언트에서 FAIL이면 공격 패킷도 보내지 않는다.
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (stack.getItem() instanceof SkillItem skillItem && !skillItem.stats().canBasicAttack()) {
				return InteractionResult.FAIL;
			}
			return InteractionResult.PASS;
		});

		// 스킬 아이템을 든 채 엔티티 우클릭 시 엔티티 상호작용을 막는다 (아이템 액자, 알레이 등에 넣기 방지).
		// FAIL이어도 바닐라는 이어서 아이템 우클릭(스킬)을 시도하므로 스킬은 정상 발동된다.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
				SkillItem.isSkillItem(player.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS);

		// 접속, 리스폰 시 저장된 캐릭터의 스탯을 다시 적용하고 스킬 아이템을 채워 준다.
		ServerPlayerEvents.JOIN.register(CharacterManager::restore);
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> CharacterManager.restore(newPlayer));
	}
}

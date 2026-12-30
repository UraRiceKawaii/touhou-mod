package com.touhoumod.event;

import com.touhoumod.team.Relations;
import com.touhoumod.team.Teams;
import com.touhoumod.respawn.Respawns;
import com.touhoumod.zone.ZoneCapture;
import net.minecraft.server.level.ServerPlayer;
import com.touhoumod.character.CharacterManager;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.item.SkillItem;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

public final class ModEvents {
	private ModEvents() {
	}

	public static void register() {
		// 평타 배율 0인 스킬 아이템은 좌클릭 공격이 엔티티에 아예 들어가지 않는다.
		// 클라이언트와 서버 양쪽에서 호출되며, 클라이언트에서 FAIL이면 공격 패킷도 보내지 않는다.
		// 같은 팀끼리는 평타가 들어가지 않는다 (팀이 없는 플레이어는 지금처럼 모두에게 맞는다).
		// 평타를 쓰면 점령 시도에서 빠진다.
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (ModEffects.blocksAttack(player)) {
				return InteractionResult.FAIL; // 충전 / 유지 중, 행동 불가, 부활 대기 중에는 평타 불가
			}
			if (Relations.isAlly(player, entity)) {
				return InteractionResult.FAIL;
			}
			if (player instanceof ServerPlayer serverPlayer) {
				ZoneCapture.interrupt(serverPlayer);
				Respawns.endProtection(serverPlayer); // 부활 무적 중에 평타를 치면 무적이 풀린다
			}
			ItemStack stack = player.getItemInHand(hand);
			if (stack.getItem() instanceof SkillItem skillItem && !skillItem.stats().canBasicAttack()) {
				return InteractionResult.FAIL;
			}
			return InteractionResult.PASS;
		});

		// 스킬 아이템을 든 채 엔티티를 우클릭할 때의 처리는 PlayerMixin#interactOn이 한다.
		// (여기서 UseEntityCallback으로 FAIL을 돌려주면 Fabric이 우클릭 처리 전체를 취소해 스킬까지 막힌다.)

		// 접속, 리스폰 시 저장된 캐릭터의 스탯을 다시 적용하고 스킬 아이템을 채워 준다.
		ServerPlayerEvents.JOIN.register(CharacterManager::restore);
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> CharacterManager.restore(newPlayer));
	}
}

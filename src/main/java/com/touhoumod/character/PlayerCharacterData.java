package com.touhoumod.character;

import com.touhoumod.TouhouMod;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

/** 플레이어가 선택한 캐릭터 id를 저장한다. 월드 저장, 재접속, 사망 후에도 유지된다. 모든 클라이언트에도 알려 준다 (르무엔의 휠체어처럼 캐릭터마다 모습이 다른 경우). */
public final class PlayerCharacterData {
	private static final AttachmentType<Identifier> SELECTED = AttachmentRegistry.create(
			TouhouMod.id("selected_character"),
			builder -> builder.persistent(Identifier.CODEC).copyOnDeath()
					.syncWith(Identifier.STREAM_CODEC, AttachmentSyncPredicate.all()));

	private PlayerCharacterData() {
	}

	public static void init() {
		// 클래스 로딩으로 attachment 타입을 등록한다.
	}

	public static CharacterDefinition get(Player player) {
		Identifier id = player.getAttached(SELECTED);
		return id == null ? null : Characters.get(id);
	}

	public static void set(Player player, CharacterDefinition definition) {
		if (definition == null) {
			player.removeAttached(SELECTED);
		} else {
			player.setAttached(SELECTED, definition.id());
		}
	}
}

package com.touhoumod.skill;

import com.touhoumod.character.CharacterDefinition;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** 스킬이 발동될 때 넘겨받는 정보. */
public record SkillContext(ServerPlayer player, ServerLevel level, ItemStack stack,
		CharacterDefinition character, SkillStats stats) {

	/** 스킬 데미지 = 고정 데미지 + 캐릭터 공격력 × 스킬 배율 */
	public float skillDamage() {
		return (float) (stats.flatDamage() + character.attack() * stats.skillMultiplier());
	}
}

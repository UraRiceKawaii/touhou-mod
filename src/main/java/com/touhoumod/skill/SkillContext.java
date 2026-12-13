package com.touhoumod.skill;

import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.level.PlayerLevels;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** 스킬이 발동될 때 넘겨받는 정보. */
public record SkillContext(ServerPlayer player, ServerLevel level, ItemStack stack,
		CharacterDefinition character, SkillStats stats) {

	/** 스킬 데미지 = 고정 데미지 + 캐릭터 공격력 × 레벨 공격력 배율 × 스킬 배율 (고정 데미지는 레벨과 상관없음) */
	public float skillDamage() {
		return (float) (stats.flatDamage()
				+ character.attack() * PlayerLevels.attackMultiplier(player) * stats.skillMultiplier());
	}
}

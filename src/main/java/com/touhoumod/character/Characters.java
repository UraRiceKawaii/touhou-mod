package com.touhoumod.character;

import com.touhoumod.skill.AreaDamageSkill;
import com.touhoumod.skill.DashSkill;
import com.touhoumod.skill.SkillStats;
import net.minecraft.resources.Identifier;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 모든 캐릭터 목록. 새 캐릭터는 여기에 정의를 추가하고,
 * 아이템 모델(assets/touhoumod/items/)과 번역(lang/)을 추가하면 된다.
 */
public final class Characters {
	private static final Map<Identifier, CharacterDefinition> REGISTRY = new LinkedHashMap<>();

	// 수치 순서: SkillStats(평타 배율, 스킬 배율, 고정 데미지, 쿨타임 초)
	public static final CharacterDefinition TEST_CHARACTER = register(CharacterDefinition.builder("test_character")
			.maxHealth(10)
			.attack(1)
			.speedMultiplier(1.0)
			.skill("test_skill_1", new SkillStats(1.0, 0.0, 0.0, 5.0), new DashSkill(3.0))
			.skill("test_skill_2", new SkillStats(0.0, 3.0, 0.0, 8.0), new AreaDamageSkill(3.0))
			.build());

	private Characters() {
	}

	private static CharacterDefinition register(CharacterDefinition definition) {
		if (REGISTRY.putIfAbsent(definition.id(), definition) != null) {
			throw new IllegalStateException("캐릭터 id 중복: " + definition.id());
		}
		return definition;
	}

	public static Collection<CharacterDefinition> all() {
		return Collections.unmodifiableCollection(REGISTRY.values());
	}

	public static CharacterDefinition get(Identifier id) {
		return REGISTRY.get(id);
	}
}

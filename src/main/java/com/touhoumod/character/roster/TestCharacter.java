package com.touhoumod.character.roster;

import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.skill.AreaDamageSkill;
import com.touhoumod.skill.DashSkill;
import com.touhoumod.skill.DashTargeting;
import com.touhoumod.skill.SkillStats;

/** 테스트 캐릭터. */
public final class TestCharacter {
	private TestCharacter() {
	}

	// 수치 순서: SkillStats(평타 배율, 스킬 배율, 고정 데미지, 쿨타임 초)
	public static CharacterDefinition create() {
		return CharacterDefinition.builder("test_character")
				.maxHealth(10)
				.attack(1)
				.speedMultiplier(1.0)
				.attackSpeed(1.6) // 초당 꽉 찬 평타 횟수 (검과 같음)
				// 최대 3블록, 속도 배율 3.5 (초당 약 15블록), 커서가 대상을 가리키면 통과
				.skill("test_skill_1", new SkillStats(1.0, 0.0, 0.0, 5.0), new DashSkill(3.0, 3.5, DashTargeting.EntityMode.PASS_THROUGH))
				.skill("test_skill_2", new SkillStats(0.0, 3.0, 0.0, 8.0), new AreaDamageSkill(3.0))
				.build();
	}
}

package com.touhoumod.character.roster;

import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.skill.AreaDamageSkill;
import com.touhoumod.skill.DashSkill;
import com.touhoumod.skill.DashTargeting;
import com.touhoumod.skill.SkillStats;
import com.touhoumod.skill.SkillTiming;

/** 테스트 캐릭터. */
public final class TestCharacter {
	private TestCharacter() {
	}

	// 수치 순서: SkillStats(평타 배율, 스킬 배율, 고정 데미지)
	// 발동 방식: SkillTiming.normal(선딜 초, 후딜 초) = 우클릭 한 번 / SkillTiming.charge(최대 충전 초, 후딜 초) = 누르고 있다가 떼면 발동
	public static CharacterDefinition create() {
		return CharacterDefinition.builder("test_character")
				.maxHealth(10)
				.attack(1)
				.speedMultiplier(1.0)
				.attackSpeed(1.6) // 초당 꽉 찬 평타 횟수 (검과 같음)
				// 대시 (일반): 선딜 0.1초, 후딜 0.5초. 최대 3블록, 속도 배율 3.5 (초당 약 15블록), 커서가 대상을 가리키면 통과
				.skill("test_skill_1", new SkillStats(1.0, 0.0, 0.0), SkillTiming.normal(0.1, 0.5), new DashSkill(3.0, 3.5, DashTargeting.EntityMode.PASS_THROUGH))
				// 범위 공격 (일반): 선딜 0.3초, 후딜 0.5초
				.skill("test_skill_2", new SkillStats(0.0, 3.0, 0.0), SkillTiming.normal(0.3, 0.5), new AreaDamageSkill(3.0))
				.build();
	}
}

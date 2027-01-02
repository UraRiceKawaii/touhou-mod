package com.touhoumod.character.roster;

import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.Origin;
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
	// 사용 방식: SkillTiming.normal() = 우클릭하면 바로 발동 / SkillTiming.charge(최대 충전 초) = 누르고 있다가 떼면 발동
	// .internalCooldown(초) = 내부 쿨타임 (다시 쓸 수 있을 때까지, 표시 없음. 충전 스킬은 동작이 끝난 뒤부터). 기본 0.8초
	public static CharacterDefinition create() {
		return CharacterDefinition.builder("test_character", Origin.NONE)
				.maxHealth(10)
				.attack(1)
				.speedMultiplier(1.0)
				.attackSpeed(1.6) // 초당 꽉 찬 평타 횟수 (검과 같음)
				// 대시 (일반): 내부 쿨타임 0.8초. 최대 3블록, 속도 배율 3.5 (초당 약 15블록), 커서가 대상을 가리키면 통과
				.skill("test_skill_1", new SkillStats(1.0, 0.0, 0.0), SkillTiming.normal().internalCooldown(0.8), new DashSkill(3.0, 3.5, DashTargeting.EntityMode.PASS_THROUGH))
				// 범위 공격 (일반): 내부 쿨타임 0.8초
				.skill("test_skill_2", new SkillStats(1.0, 3.0, 0.0), SkillTiming.normal().internalCooldown(0.8), new AreaDamageSkill(3.0))
				.build();
	}
}

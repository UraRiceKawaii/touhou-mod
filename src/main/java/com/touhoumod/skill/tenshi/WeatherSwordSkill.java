package com.touhoumod.skill.tenshi;

import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillContext;

/** 비상의 검 (텐시 스킬 1, 패시브): 우클릭 효과가 없다. 날씨 효과는 {@link TenshiWeather}가 텐시의 모든 평타에 적용한다. */
public final class WeatherSwordSkill implements Skill {
	@Override
	public boolean isPassive() {
		return true;
	}

	@Override
	public boolean use(SkillContext context) {
		return false;
	}
}

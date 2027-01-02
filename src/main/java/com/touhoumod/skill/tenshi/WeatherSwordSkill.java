package com.touhoumod.skill.tenshi;

import com.touhoumod.character.roster.Tenshi;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillContext;
import com.touhoumod.skill.SkillDescription;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** 비상의 검 (텐시 스킬 1, 패시브): 우클릭 효과가 없다. 날씨 효과는 {@link TenshiWeather}가 텐시의 모든 평타에 적용한다. */
public final class WeatherSwordSkill implements Skill {
	@Override
	public boolean isPassive() {
		return true;
	}

	/** 날씨마다 한 줄. 지금 날씨(버프창에 걸린 효과)만 밝게. */
	@Override
	public void describe(SkillDescription description) {
		description.text();
		for (Weather weather : Weather.values()) {
			boolean now = description.viewer() != null && description.viewer().hasEffect(weather.effect());
			description.add(Component.translatable("tooltip.touhoumod.weather", weather.displayName(),
							Component.translatable("tooltip.touhoumod.weather." + weather.id(),
									SkillDescription.number(Tenshi.CLEAR_DAMAGE), SkillDescription.number(Tenshi.RAIN_PUSH))),
					now ? ChatFormatting.GREEN : ChatFormatting.GRAY);
		}
	}

	@Override
	public boolean use(SkillContext context) {
		return false;
	}
}

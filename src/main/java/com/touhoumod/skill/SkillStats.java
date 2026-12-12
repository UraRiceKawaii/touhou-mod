package com.touhoumod.skill;

import com.touhoumod.util.Ticks;

/**
 * 스킬 아이템 하나의 수치 설정.
 *
 * @param attackMultiplier 평타 배율. 평타 데미지 = 캐릭터 공격력 × 이 값. 0 이하면 좌클릭 공격이 막힌다.
 * @param skillMultiplier  스킬 배율. 스킬 데미지 = 고정 데미지 + 캐릭터 공격력 × 이 값.
 * @param flatDamage       스킬 고정 데미지.
 * @param cooldownSeconds  우클릭 스킬 쿨타임(초). 소수점 가능.
 */
public record SkillStats(double attackMultiplier, double skillMultiplier, double flatDamage, double cooldownSeconds) {
	public SkillStats {
		if (attackMultiplier < 0 || skillMultiplier < 0 || flatDamage < 0 || cooldownSeconds < 0) {
			throw new IllegalArgumentException("SkillStats 값은 음수일 수 없습니다");
		}
	}

	public boolean canBasicAttack() {
		return attackMultiplier > 0;
	}

	/** 마인크래프트 틱 단위 쿨타임 (1초 = 20틱). */
	public int cooldownTicks() {
		return Ticks.fromSeconds(cooldownSeconds);
	}
}

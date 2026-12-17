package com.touhoumod.skill;

/**
 * 스킬 아이템 하나의 데미지 수치. 사용 방식과 내부 쿨타임은 {@link SkillTiming}.
 *
 * @param attackMultiplier 평타 배율. 평타 데미지 = 캐릭터 공격력 × 이 값. 0 이하면 좌클릭 공격이 막힌다.
 * @param skillMultiplier  스킬 배율. 스킬 데미지 = 고정 데미지 + 캐릭터 공격력 × 이 값.
 * @param flatDamage       스킬 고정 데미지.
 */
public record SkillStats(double attackMultiplier, double skillMultiplier, double flatDamage) {
	public SkillStats {
		if (attackMultiplier < 0 || skillMultiplier < 0 || flatDamage < 0) {
			throw new IllegalArgumentException("SkillStats 값은 음수일 수 없습니다");
		}
	}

	public boolean canBasicAttack() {
		return attackMultiplier > 0;
	}
}

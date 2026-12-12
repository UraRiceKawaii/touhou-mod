package com.touhoumod.skill;

/**
 * 스킬 아이템의 우클릭 효과. 서버에서만 호출된다.
 * 새 스킬은 이 인터페이스를 구현하는 클래스를 하나 만들면 된다.
 */
@FunctionalInterface
public interface Skill {
	/**
	 * 스킬을 발동한다.
	 *
	 * @return 실제로 발동했으면 true (쿨타임이 시작된다). false면 쿨타임 없이 무시된다.
	 */
	boolean use(SkillContext context);
}

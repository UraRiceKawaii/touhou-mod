package com.touhoumod.skill;

import net.minecraft.server.level.ServerPlayer;

/**
 * 스킬 아이템의 우클릭 효과. 서버에서만 호출된다.
 * 새 스킬은 이 인터페이스를 구현하는 클래스를 하나 만들면 된다.
 * 궁극기가 아닌 스킬의 선딜, 충전, 후딜은 {@link SkillCasts}가 처리하고, 스킬은 발동 순간({@link #use})만 구현한다.
 */
@FunctionalInterface
public interface Skill {
	/**
	 * 스킬을 발동한다 (선딜이 끝난 순간, 충전 스킬은 뗀 순간).
	 *
	 * @return 실제로 발동했으면 true (후딜이 시작된다). false면 후딜 없이 끝난다.
	 */
	boolean use(SkillContext context);

	/** 지금 시작할 수 있는지 (선딜을 시작하기 전에 확인). 예: 공중 돌진은 땅에 닿기 전까지 한 번. */
	default boolean canStart(ServerPlayer player) {
		return true;
	}

	/** 발동한 동작이 아직 진행 중인지 (돌진 이동, 방어 자세 등). true인 동안 후딜을 세지 않는다. */
	default boolean busy(ServerPlayer player) {
		return false;
	}

	/** 충전 중 매 틱 (지금 떼면 어떻게 될지 시전자에게 보여 줄 때). context.charge()는 지금 충전 정도. */
	default void preview(SkillContext context) {
	}

	/** 충전이 끝나거나(발동, 취소) 시전이 사라질 때. 미리보기를 지운다. */
	default void endPreview(ServerPlayer player) {
	}
}

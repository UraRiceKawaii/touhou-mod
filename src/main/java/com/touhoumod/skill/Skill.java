package com.touhoumod.skill;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * 스킬 아이템의 우클릭 효과. 서버에서만 호출된다.
 * 새 스킬은 이 인터페이스를 구현하는 클래스를 하나 만들면 된다.
 * 궁극기가 아닌 스킬의 충전과 내부 쿨타임은 {@link SkillCasts}가 처리하고, 스킬은 발동 순간({@link #use})만 구현한다.
 */
@FunctionalInterface
public interface Skill {
	/**
	 * 스킬을 발동한다 (우클릭한 순간, 충전 스킬은 뗀 순간).
	 *
	 * @return 실제로 발동했으면 true (내부 쿨타임이 시작된다). false면 내부 쿨타임 없이 끝난다.
	 */
	boolean use(SkillContext context);

	/**
	 * 아이템에 마우스를 올렸을 때의 설명. 문구({@code tooltip.touhoumod.skill.<아이템 id>})에 들어갈 숫자를 실제 수치에서 넘긴다.
	 * 클라이언트에서 불린다. 기본은 숫자 없는 문구와 데미지 줄.
	 */
	default void describe(SkillDescription description) {
		description.text();
		description.damage();
	}

	/** 지금 시작할 수 있는지 (발동, 충전을 시작하기 전에 확인). 예: 공중 돌진은 땅에 닿기 전까지 한 번. */
	default boolean canStart(ServerPlayer player) {
		return true;
	}

	/** 발동한 동작이 아직 진행 중인지 (돌진 이동, 방어 자세 등). 충전 스킬은 이것이 false가 된 순간부터 내부 쿨타임을 센다. */
	default boolean busy(ServerPlayer player) {
		return false;
	}

	/**
	 * true면 일반 스킬도 발동한 동작이 끝난 뒤({@link #busy}가 false가 된 순간)부터 내부 쿨타임을 센다.
	 * (충전 스킬은 항상 그렇다.) 예: 그라운드 윙은 돌진과 날려 보내기가 모두 끝난 순간부터.
	 */
	default boolean cooldownAfterAction() {
		return false;
	}

	/**
	 * 끝난 동작이 취소로 끝났는지 ({@link #cooldownAfterAction} 스킬, 충전 스킬). true면 내부 쿨타임을 돌리지 않는다.
	 * {@link #busy}가 false가 된 뒤 한 번 불리므로, 취소 표시는 여기서 읽으면서 지운다. 예: 천리안 시전 중 CC에 걸림.
	 */
	default boolean takeCancelled(ServerPlayer player) {
		return false;
	}

	/** 충전 중 매 틱 (지금 떼면 어떻게 될지 시전자에게 보여 줄 때). context.charge()는 지금 충전 정도. */
	default void preview(SkillContext context) {
	}

	/** 충전이 끝나거나(발동, 취소) 시전이 사라질 때. 미리보기를 지운다. */
	default void endPreview(ServerPlayer player) {
	}

	// ---------- 유지형 스킬 ({@link SkillTiming#channel}) ----------
	// 유지형 스킬은 우클릭한 순간 {@link #use}로 시작한다 (false면 시작하지 않고 내부 쿨타임도 없음).
	// 누르고 있는 동안 매 틱 {@link #channelTick}, 떼거나 끊기면 {@link #channelEnd}가 한 번 불린다.

	/** 유지 중 매 틱. age = 시작 뒤 지난 틱 (시작한 틱이 0). */
	default void channelTick(SkillContext context, int age) {
	}

	/** 유지가 끝났을 때 (뗌, CC, 죽음, 다른 칸으로 바꿈 등). 남은 효과를 정리한다. */
	default void channelEnd(ServerPlayer player) {
	}

	/**
	 * 유지가 끝났을 때, 어떻게 끝났는지와 함께. released = 우클릭을 떼서 끝남 (false = CC, 죽음, 다른 칸으로 바꿈 등으로 끊김).
	 * 뗄 때만 무언가 발동하는 스킬(기습 등)은 이것을 구현한다. 기본은 {@link #channelEnd(ServerPlayer)}.
	 */
	default void channelEnd(ServerPlayer player, boolean released) {
		channelEnd(player);
	}

	/**
	 * 궁극기: 쓰는 순간(use가 true를 돌려줄 때) 게이지를 쓰는지. false면 스킬이 실제로 발동하는 순간 직접
	 * {@code UltimateGauge.consume}을 부른다 (예: 첫 우클릭은 준비, 두 번째 우클릭에 발동하는 궁극기).
	 */
	default boolean consumesUltimateOnUse() {
		return true;
	}

	/**
	 * 궁극기: 이번 우클릭이 이미 시작한 궁극기의 이어지는 사용인지 (두 번 눌러 쓰는 궁극기의 두 번째 누름 등).
	 * true면 궁극기 이름을 다시 띄우지 않는다 ({@link com.touhoumod.skill.fx.UltimateTitles}). use보다 먼저 불린다.
	 */
	default boolean isFollowUpUse(ServerPlayer player) {
		return false;
	}

	/** 궁극기: 게이지가 차지 않아도 지금 누를 수 있는지 (켜 둔 궁극기를 해제하는 누름). 클라이언트에서도 불린다 (본인). */
	default boolean usableWithoutGauge(Player player) {
		return false;
	}

	/** true면 우클릭을 누른 채로 있어도 다시 쓰지 않는다 (한 번 더 누르면 해제, 확정되는 궁극기). 클라이언트가 쓴다. */
	default boolean needsFreshPress() {
		return false;
	}

	/** 화면에 띄울 궁극기 이름 (번역 키). 기본은 아이템 이름. 상태에 따라 이름이 바뀌는 궁극기만 구현한다. */
	default String titleKey(ServerPlayer player, String itemKey) {
		return itemKey;
	}

	/**
	 * 팀전에서 자기 팀 부활 구역 안에서도 쓸 수 있는지 (규칙: {@link com.touhoumod.respawn.SpawnZoneRules}). 기본은 쓸 수 없다.
	 * 이동하거나 준비만 하는 스킬만 true로 한다.
	 */
	default boolean usableInSpawnZone() {
		return false;
	}

	/**
	 * 이 스킬을 켠 채로 자기 팀 부활 구역에 들어왔다: 켜져 있으면 끝내고 true. 안에 있는 동안 매 틱 불린다.
	 * 충전과 유지형은 공통으로 끝나므로, 그 밖에 켜 두는 스킬(방패, 주행, 조준 모드 등)만 구현한다.
	 */
	default boolean endInSpawnZone(ServerPlayer player) {
		return false;
	}

	/** 항상 적용되는 패시브인지. true면 우클릭해도 아무 일도 없다 (손 흔들기, 점령 끊김도 없음). */
	default boolean isPassive() {
		return false;
	}
}

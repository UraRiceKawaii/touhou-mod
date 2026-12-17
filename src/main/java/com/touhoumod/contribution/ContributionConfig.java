package com.touhoumod.contribution;

/**
 * 기여도 점수를 한곳에 모아 둔 설정. 숫자만 바꾸면 된다.
 * 점수를 주는 규칙은 {@link Contributions}, 항목 목록은 {@link ContributionSource}.
 * 점수는 소수로 쌓이고, 항목별로 반올림해서 보여 준다 (합계 = 반올림한 항목의 합).
 */
public final class ContributionConfig {
	private ContributionConfig() {
	}

	// ===================== 전투 =====================

	/** 킬 1번. 킬 판정은 경험치와 같다 ({@code CombatCredit}). */
	public static final double KILL = 100.0;

	/**
	 * 어시스트 1번. 판정은 경험치와 같다: 죽은 적에게 최근
	 * {@code LevelConfig.ASSIST_WINDOW_SECONDS}초 안에 데미지를 준 사람 중 킬한 사람을 뺀 모두.
	 */
	public static final double ASSIST = 50.0;

	/**
	 * 상대 팀 플레이어에게 준 데미지 1당 (체력 1 = 하트 반 칸).
	 * 실제로 줄어든 체력(흡수 체력 포함)만 센다. 방어구로 줄어든 만큼, 죽은 뒤 넘치는 데미지는 빠진다.
	 */
	public static final double DAMAGE_PER_HP = 5.0;

	/** 아군을 회복시킨 양 1당 (체력 1). 회복 스킬이 생기면 {@link Contributions#onHealed}를 부르면 된다. */
	public static final double HEAL_PER_HP = 5.0;

	// ===================== 점령 =====================

	/** 점령 성공에 참여 (참여자 각자). */
	public static final double CAPTURE = 60.0;

	/** 상대 팀 점령지를 뺏는 중 바닥 겹이 1개 줄어들 때마다 (그때 시도 중인 참여자 각자, 점령이 끊겨도 받는다). */
	public static final double ENEMY_RING_REMOVED = 5.0;

	/** 우리 팀 점령지 바닥 원 안에 있을 때 1초마다 (매 틱 1/20씩 쌓인다). */
	public static final double ZONE_PER_SECOND = 2.0;

	/** 우리 팀 점령지를 점령 시도 중인 상대를 때려서 그 상대의 시도가 취소되면 (죽여서 취소돼도 받는다). */
	public static final double BREAK_CAPTURE = 30.0;

	// ===================== 그 밖 =====================

	/** 게임 중에만 기여도를 얻는지. false면 게임 밖에서도 얻는다 (연습용). */
	public static final boolean ONLY_DURING_MATCH = true;

	/** 게임이 끝나면 결과 화면이 자동으로 떠 있는 시간 (초). 그 뒤로는 다음 게임 전까지 탭을 누르면 다시 보인다. */
	public static final int RESULT_SCREEN_SECONDS = 10;
}

package com.touhoumod.ffa;

/**
 * 개인전 수치를 모아 둔 곳: 인원, 점수, 시간, 궁극기 게이지, 경험치. 숫자만 바꾸면 된다.
 * (팀전 수치는 {@code match.MatchConfig}, {@code zone.ZoneConfig} 등에 그대로 있다.)
 */
public final class FfaConfig {
	private FfaConfig() {
	}

	// ===================== 인원 =====================

	/** 최소 참가 인원 (접속 중인 참가자가 이보다 적으면 시작할 수 없다). */
	public static final int MIN_PLAYERS = 3;

	/** 최대 참가 인원. */
	public static final int MAX_PLAYERS = 8;

	// ===================== 점수 =====================

	/** 킬 점수. */
	public static final int KILL_POINTS = 3;

	/** 현재 1등(점수가 {@link #LEADER_MIN_SCORE} 이상인 최고 점수, 공동 포함)을 잡으면 더 주는 점수. */
	public static final int LEADER_BONUS_POINTS = 2;

	/** 1등 보너스를 받으려면 잡힌 1등이 가지고 있어야 하는 최소 점수. */
	public static final int LEADER_MIN_SCORE = 1;

	/** 거점 원 안에 혼자 이 시간(초) 동안 있을 때마다 {@link #ZONE_POINTS}점. 나가면 처음부터 다시 센다. */
	public static final double ZONE_POINT_SECONDS = 5.0;

	/** 거점 점수. */
	public static final int ZONE_POINTS = 1;

	/** 이 점수를 먼저 얻으면 바로 승리. */
	public static final int WIN_SCORE = 30;

	// ===================== 시간 =====================

	/** 게임 시간 (초). 끝나면 점수 → 킬 수 → 준 데미지 순으로 비교, 모두 같으면 공동 우승. */
	public static final int DURATION_SECONDS = 300;

	// ===================== 배치 =====================

	/** 거점 반지름 (블록). */
	public static final int ZONE_RADIUS = 9;

	/** 거점 원 안에서 가운데와 비슷한 높이(위아래 {@link #ZONE_HEIGHT_BAND}블록)로 걸을 수 있어야 하는 비율. */
	public static final double ZONE_MIN_COVERAGE = 0.7;

	/** 거점 넓이 비율을 잴 때 "비슷한 높이"로 치는 위아래 블록 수. 거점 안에 있는지 판정에도 쓴다. */
	public static final int ZONE_HEIGHT_BAND = 2;

	/** 거점끼리 떨어져야 하는 최소 거리 (블록). */
	public static final double ZONE_MIN_DISTANCE = 30.0;

	/** 부활 지점 수 = 사람 × 이 값 (최소 {@link #MIN_SPAWNS}). */
	public static final int SPAWNS_PER_PLAYER = 3;

	/** 부활 지점 최소 수. */
	public static final int MIN_SPAWNS = 12;

	/** 부활 지점은 거점 원에서 이만큼 더 떨어진 곳에 (블록). */
	public static final int SPAWN_ZONE_MARGIN = 3;

	/** 자동 생성할 때 범위 가장자리(경계벽)에서 떨어지는 거리 (블록, 부활 지점). 거점은 원 전체가 범위 안에 들게. */
	public static final int EDGE_MARGIN = 3;

	/** 범위 한 변의 최대 길이 (블록). 이보다 크면 생성하지 않는다. */
	public static final int MAX_ARENA_SIZE = 512;

	/** 승인 후 시작까지 카운트다운 (초). */
	public static final int COUNTDOWN_SECONDS = 10;

	/** 생성할 때 한 틱에 살펴보는 블록 수 (서버가 멈추지 않게 여러 틱에 나눔). */
	public static final int SCAN_BLOCKS_PER_TICK = 60_000;

	/** 생성할 때 한 틱에 넓이 비율을 재는 거점 후보 수. */
	public static final int ZONE_CANDIDATES_PER_TICK = 250;

	/** 거점 후보로 살펴볼 자리 수, 부활 지점 후보로 살펴볼 자리 수. */
	public static final int ZONE_CANDIDATES = 2500;
	public static final int SPAWN_CANDIDATES = 5000;

	// ===================== 궁극기 게이지 =====================

	/** 1초마다 저절로 차는 양. */
	public static final double ULT_PER_SECOND = 0.5;

	/** 적에게 준 데미지 1당 차는 양. */
	public static final double ULT_PER_DAMAGE = 1.0;

	/** 거점 원 안에 있을 때 1초마다 더 차는 양 (혼자가 아니어도 참). */
	public static final double ULT_ZONE_PER_SECOND = 2.5;

	// ===================== 경험치 =====================

	/** 거점 원 안에 혼자 있을 때 1초마다 얻는 경험치 (킬, 어시스트, 역전 보너스는 팀전과 같음, 점령 경험치는 없음). */
	public static final double XP_ZONE_PER_SECOND = 2.5;

	// ===================== 거점 판정 =====================

	/** 거점 안으로 치는 높이: 거점 바닥에서 아래로 이만큼, 위로 이만큼 (블록). 다른 층은 빠진다. */
	public static final double ZONE_OCCUPY_BELOW = 1.5;
	public static final double ZONE_OCCUPY_ABOVE = 3.0;

	/** 화면 표시를 보내는 간격 (틱). */
	public static final int SYNC_INTERVAL_TICKS = 5;

	// ===================== 부활 =====================

	/** 부활 지점 근처에 적이 없어야 하는 거리 (블록). */
	public static final double RESPAWN_SAFE_DISTANCE = 25.0;

	/** 적이 없는 부활 지점 중 거점에 가까운 몇 곳에서 무작위로 고를지. */
	public static final int RESPAWN_NEAREST_CHOICES = 3;

	/** 부활 직후 무적 (초). 공격하거나 스킬을 쓰면 바로 풀린다. */
	public static final double RESPAWN_INVULNERABLE_SECONDS = 2.0;

	// ===================== 화면 =====================

	/** 게임이 끝나고 결과 화면이 자동으로 떠 있는 시간 (초). */
	public static final int RESULT_SCREEN_SECONDS = 12;
}

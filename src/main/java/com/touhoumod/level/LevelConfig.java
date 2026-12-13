package com.touhoumod.level;

import com.touhoumod.skill.fx.SoundFx;
import net.minecraft.sounds.SoundEvents;

/**
 * 레벨 / 경험치 수치를 한곳에 모아 둔 설정. 숫자만 바꾸면 된다.
 * 레벨 규칙은 {@link PlayerLevels}, 킬/어시스트 판정은 {@link CombatCredit}.
 */
public final class LevelConfig {
	private LevelConfig() {
	}

	// ===================== 레벨 =====================

	/**
	 * 다음 레벨까지 필요한 경험치. 칸 수 + 1 = 최대 레벨.
	 * {100, 150}: 1→2레벨 100, 2→3레벨 150 (누적 250이면 3레벨 = 만렙). 만렙 이후 경험치는 버린다.
	 */
	public static final int[] XP_TO_NEXT = {100, 150};

	/** 레벨이 1 오를 때마다 늘어나는 공격력 (기본 공격력 대비 비율). 0.15 = 2레벨 +15%, 3레벨 +30%. */
	public static final double ATTACK_BONUS_PER_LEVEL = 0.15;

	/**
	 * 레벨이 1 오를 때마다 늘어나는 최대 체력 (캐릭터 기본 최대 체력 대비 비율). 0.10 = 2레벨 +10%, 3레벨 +20%.
	 * 레벨이 오르면 늘어난 만큼 현재 체력도 같이 찬다 (완전 회복은 아님).
	 */
	public static final double HEALTH_BONUS_PER_LEVEL = 0.10;

	/** 게임 중에만 경험치를 얻는지. false면 게임 밖에서도 얻는다 (연습용). */
	public static final boolean XP_ONLY_DURING_MATCH = true;

	// ===================== 경험치 얻는 방법 =====================

	/**
	 * 우리 팀 점령지 바닥 원 안에 서 있을 때 1초마다 얻는 경험치. 소수점 가능:
	 * 경험치는 정수로 주고 남는 소수점은 모아 뒀다가 다음 초에 더한다 (2.5면 2, 3, 2, 3 ...).
	 */
	public static final double STAND_XP_PER_SECOND = 2.5;

	/** 점령 성공 기본 경험치 (인원 보너스를 곱한 뒤 참여자끼리 똑같이 나눈다, 반올림). */
	public static final int CAPTURE_XP = 30;

	/** 점령 인원 보너스: [0] = 1명, [1] = 2명, [2] = 3명 이상. 1명 30, 2명 각자 20, 3명 각자 15. */
	public static final double[] CAPTURE_CROWD_BONUS = {1.0, 1.3, 1.5};

	/** 킬 경험치. */
	public static final int KILL_XP = 30;

	/** 어시스트 경험치 (킬한 사람 제외, 최근 {@link #ASSIST_WINDOW_SECONDS}초 안에 데미지를 준 모두). */
	public static final int ASSIST_XP = 15;

	/** 어시스트로 인정되는 시간 (초). 킬한 사람이 따로 없을 때 마지막으로 때린 사람을 찾는 시간이기도 하다. */
	public static final double ASSIST_WINDOW_SECONDS = 10.0;

	/** 역전 보너스: 나보다 레벨이 높은 적을 킬하면 레벨 차이 1당 이만큼 추가 (어시스트는 해당 없음). */
	public static final int COMEBACK_XP_PER_LEVEL = 10;

	// ===================== 연출 =====================

	public static final SoundFx LEVEL_UP_SOUND = SoundFx.of(SoundEvents.PLAYER_LEVELUP, 0.8f, 1.0f);
	public static final SoundFx LEVEL_UP_SOUND_2 = SoundFx.of(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 1.2f);

	/** 레벨 업 파티클: 몸 주변 고리 점 개수, 반지름, 위로 솟는 반짝이 개수. */
	public static final int LEVEL_UP_RING_POINTS = 24;
	public static final double LEVEL_UP_RING_RADIUS = 0.9;
	public static final int LEVEL_UP_SPARKLES = 30;

	/** 다른 플레이어의 레벨, 캐릭터, 궁극기 상태(탭 목록용)를 확인해 바뀌었으면 보내는 간격 (틱). */
	public static final int STATUS_SYNC_INTERVAL_TICKS = 10;

	// ===================== 계산 =====================

	public static int maxLevel() {
		return XP_TO_NEXT.length + 1;
	}

	/** 만렙까지 필요한 누적 경험치. */
	public static int maxTotalXp() {
		int sum = 0;
		for (int xp : XP_TO_NEXT) {
			sum += xp;
		}
		return sum;
	}

	/** 누적 경험치 → 레벨. */
	public static int levelFor(int totalXp) {
		int level = 1;
		int need = 0;
		for (int xp : XP_TO_NEXT) {
			need += xp;
			if (totalXp < need) {
				return level;
			}
			level++;
		}
		return level;
	}

	/** 이 레벨이 되는 데 필요한 누적 경험치. */
	public static int totalXpAt(int level) {
		int sum = 0;
		for (int i = 0; i < level - 1 && i < XP_TO_NEXT.length; i++) {
			sum += XP_TO_NEXT[i];
		}
		return sum;
	}

	/** 공격력 배율 (1레벨 1.0, 2레벨 1.15, 3레벨 1.3). */
	public static double attackMultiplier(int level) {
		return 1.0 + ATTACK_BONUS_PER_LEVEL * (Math.max(1, level) - 1);
	}

	/** 최대 체력 배율 (1레벨 1.0, 2레벨 1.1, 3레벨 1.2). */
	public static double healthMultiplier(int level) {
		return 1.0 + HEALTH_BONUS_PER_LEVEL * (Math.max(1, level) - 1);
	}

	/** 점령 성공 때 참여자 한 명이 받는 경험치. */
	public static int captureXpEach(int capturers) {
		if (capturers <= 0) {
			return 0;
		}
		double bonus = CAPTURE_CROWD_BONUS[Math.min(capturers, CAPTURE_CROWD_BONUS.length) - 1];
		return (int) Math.round(CAPTURE_XP * bonus / capturers);
	}
}

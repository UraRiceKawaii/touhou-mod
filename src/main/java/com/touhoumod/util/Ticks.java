package com.touhoumod.util;

/**
 * 초 ↔ 틱 변환. 충전 시간, 내부 쿨타임, 지속 시간, 시전 시간은 모두 서버 틱(1초 = 20틱)으로 계산한다.
 * 설정은 읽기 쉽게 초로 적고, 실제 계산은 이 클래스로 바꾼 틱 값을 쓴다.
 * (서버가 느려져 초당 20틱이 안 나와도, 모든 플레이어에게 같은 틱 수만큼 적용된다.)
 */
public final class Ticks {
	public static final int PER_SECOND = 20;

	private Ticks() {
	}

	/** 초를 틱으로 바꾼다 (반올림). 0초 = 0틱. */
	public static int fromSeconds(double seconds) {
		return (int) Math.round(seconds * PER_SECOND);
	}

	/** 초를 틱으로 바꾸되 최소 1틱. 지속 시간처럼 0이면 의미가 없는 값에 쓴다. */
	public static int fromSecondsAtLeastOne(double seconds) {
		return Math.max(1, fromSeconds(seconds));
	}
}

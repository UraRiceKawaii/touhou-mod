package com.touhoumod.zone;

/**
 * 점령지 종류. 설치할 때 반지름과 기본 점령 시간을 정하고, 점령지마다 그 값을 따로 저장한다.
 * 바닥 겹 수는 반지름 + 1 (중심 0겹 ~ 반지름 겹).
 *
 * <ul>
 *   <li>NORMAL: 기본 점령지. 반지름 9 (10겹), 기본 점령 시간 5초. 최대 재점령 10초, 1명 기준 끝까지 퍼지는 데 15초.</li>
 *   <li>SMALL: 작은 점령지. 반지름 6 (7겹), 기본 점령 시간 4초. 최대 재점령 7.5초, 1명 기준 끝까지 퍼지는 데 10.5초.</li>
 * </ul>
 * 상대 팀 점령지를 뺏는 시간 = 기본 점령 시간 + 바뀐 겹당 {@link ZoneConfig#CAPTURE_SECONDS_PER_ENEMY_RING}초.
 *
 * @param id          명령어 이름 (/touhou zone create small)
 * @param radius      바닥 원 반지름 (블록)
 * @param baseSeconds 1명 기준 기본 점령 시간 (초)
 */
public enum ZoneType {
	NORMAL("normal", 9, 5.0),
	SMALL("small", 6, 4.0);

	private final String id;
	private final int radius;
	private final double baseSeconds;

	ZoneType(String id, int radius, double baseSeconds) {
		this.id = id;
		this.radius = radius;
		this.baseSeconds = baseSeconds;
	}

	public String id() {
		return id;
	}

	public int radius() {
		return radius;
	}

	public double baseSeconds() {
		return baseSeconds;
	}

	/** 반지름과 기본 점령 시간이 이 종류와 같은 종류. 없으면 null (직접 수정한 점령지). */
	public static ZoneType match(int radius, double baseSeconds) {
		for (ZoneType type : values()) {
			if (type.radius == radius && Math.abs(type.baseSeconds - baseSeconds) < 1e-6) {
				return type;
			}
		}
		return null;
	}
}

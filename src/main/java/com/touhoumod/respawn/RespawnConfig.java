package com.touhoumod.respawn;

/** 부활 수치를 한곳에 모아 둔 설정. 숫자만 바꾸면 된다. */
public final class RespawnConfig {
	/** 부활 직후 무적 시간 (초). 무적 중에 평타나 스킬을 쓰면 바로 풀린다. */
	public static final double INVULNERABLE_SECONDS = 2.0;

	// ---------- 무적 표시 파티클 (플레이어 몸을 도는 고리) ----------

	/** 몇 틱마다 그릴지. */
	public static final int PROTECTION_PARTICLE_INTERVAL = 2;
	/** 고리 반지름, 점 개수, 한 바퀴 도는 틱 수. */
	public static final double PROTECTION_RING_RADIUS = 0.7;
	public static final int PROTECTION_RING_POINTS = 6;
	public static final int PROTECTION_SPIN_TICKS = 20;
	/** 파티클 색 (흰색)과 크기. 팀 색 점도 함께 섞어 그린다. */
	public static final int PROTECTION_COLOR = 0xFFFFFF;
	public static final float PROTECTION_PARTICLE_SIZE = 0.9f;

	// ---------- 부활 포인트 바닥 ----------

	/** 부활 포인트 발밑에 까는 팀 색 콘크리트 바닥의 한 변 길이 (홀수, 포인트가 가운데). */
	public static final int FLOOR_SIZE = 7;

	// ---------- 부활 포인트 파티클 (은은한 팀 색 기둥) ----------

	/** 몇 틱마다 그릴지. */
	public static final int SPAWN_POINT_PARTICLE_INTERVAL = 4;
	/** 한 번에 그리는 점 개수, 퍼지는 반지름, 기둥 높이. */
	public static final int SPAWN_POINT_PARTICLES = 3;
	public static final double SPAWN_POINT_RADIUS = 0.6;
	public static final double SPAWN_POINT_HEIGHT = 2.0;
	public static final float SPAWN_POINT_PARTICLE_SIZE = 0.8f;

	private RespawnConfig() {
	}
}

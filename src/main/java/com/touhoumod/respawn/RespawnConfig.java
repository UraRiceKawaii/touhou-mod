package com.touhoumod.respawn;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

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

	// ---------- 부활 지역 (= 부활 포인트 바닥 표시) ----------

	/**
	 * 부활 지역 정사각형 한 변의 블록 수 (고정, 홀수, 포인트가 가운데). 23 = 중심에서 사방으로 11블록씩.
	 * 부활 구역(발코니) 바닥도 같은 크기로 깔린다. 지역 높이는 제한 없음.
	 */
	public static final int ZONE_SIZE = 23;

	// ---------- 부활 구역 (발코니) ----------

	/** 발코니 바닥이 클릭한 블록(명령어는 발밑 블록)보다 몇 블록 위에 깔리는지. */
	public static final int BALCONY_FLOOR_HEIGHT = 6;
	/** 단상 바닥 위로 비우는 높이 (블록 수). 벽은 없다. 바닥은 팀 색 콘크리트 (부활 지역 바닥 표시). */
	public static final int BALCONY_CLEAR_HEIGHT = 6;
	/**
	 * 발코니 바닥 아래를 기준 블록(1층 바닥) 바로 위까지 꽉 채우는 블록. 떠 있지 않고, 네 옆면이 수직 벽이 되어
	 * 1층에서 기어오를 발판이 생기지 않는다.
	 */
	public static final BlockState BALCONY_FILL_BLOCK = Blocks.STONE_BRICKS.defaultBlockState();

	/**
	 * 상대 팀 부활 지역은 보이지 않는 벽처럼 막는다. 그래도 안에 들어와 있으면 (설치, 순간이동 등)
	 * 가장 가까운 경계 밖으로 옮기는데, 그때 경계에서 띄우는 거리 (블록).
	 */
	public static final double ZONE_PUSH_MARGIN = 0.02;
	/** "상대 팀 부활 지역입니다" 액션바를 다시 띄우기까지 최소 틱 (벽에 닿아 있는 동안 도배 방지). */
	public static final int ZONE_MESSAGE_INTERVAL_TICKS = 20;

	// ---------- 부활 지역 경계 파티클 (은은한 팀 색 벽) ----------

	/** 몇 틱마다 그릴지. */
	public static final int ZONE_BORDER_PARTICLE_INTERVAL = 5;
	/** 한 번에 경계 한 바퀴에 뿌리는 점 개수 (한 변 길이 1블록당). */
	public static final double ZONE_BORDER_PARTICLES_PER_BLOCK = 0.6;
	/** 바닥에서 몇 블록 높이까지 점을 뿌릴지 (보이는 높이일 뿐, 실제 지역은 높이 제한 없음). */
	public static final double ZONE_BORDER_HEIGHT = 2.5;
	public static final float ZONE_BORDER_PARTICLE_SIZE = 0.7f;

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

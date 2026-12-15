package com.touhoumod.map;

import com.touhoumod.respawn.SpawnPoint;
import com.touhoumod.respawn.SpawnPoints;
import com.touhoumod.team.ZoneTeam;
import com.touhoumod.zone.ZoneType;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1번 맵. x, z는 맵 좌표 (명령어로 지으면 절대 좌표 그대로, 아이템으로 지으면 클릭한 블록이 (0, 0)), 높이는 명령어를 쓴 플레이어 발밑 블록(= 1층 바닥 블록 높이, 아래 "높이 0") 기준.
 *
 * <pre>
 *            x -41 ............................. 41
 *   z -63           ┌ 블루 부활 구역 (x 18~40) ┐   ← 1층 위 높이 6, 남쪽만 열림
 *   z -39 ┌─────────┘                           │
 *         │ 계단  B(-11,-25)          A(29,-25)  │  위쪽 1층
 *   z -10 ├──────────── 성벽 2층 (높이 6) ────────┤
 *         │            C(0,0) 작은 점령지          │
 *   z  10 ├─────────────────────────────────────┤
 *         │ E(-29,25)          D(11,25)    계단  │  아래쪽 1층
 *   z  39 │                          ┌──────────┘
 *   z  63 └ 레드 부활 구역 (x -40~-18) ┘            ← 1층 위 높이 6, 북쪽만 열림
 * </pre>
 *
 * <ul>
 *   <li>1층: x -41~41, z -39~39 바닥. 부활 구역 자리(블루 x 18~40, z -63~-40 / 레드 x -40~-18, z 40~63)까지 바닥을 깔고,
 *       부활 구역 아래는 발코니를 지을 때 꽉 채워진다.</li>
 *   <li>성벽(2층): z -10~10을 가로지르는 높이 6 덩어리. 위쪽과 아래쪽 1층을 나눈다. 가장자리에서 1층으로 뛰어내릴 수 있다.</li>
 *   <li>계단: B 서쪽(x -41~-27, 성벽 북쪽 면)과 D 동쪽(x 27~41, 성벽 남쪽 면)에서 성벽 위로 올라간다.</li>
 *   <li>바깥 벽: 1층 바닥을 둘러싼 칸에 자동으로 세운다 (부활 구역 쪽으로 튀어나온 모양까지). 벽 위는 배리어.</li>
 *   <li>부활 구역: 23×23 발코니 ({@link SpawnPoints}가 지음). 아래는 1층 바닥까지 꽉 차 있고, 본체 쪽 면은 높이 6의
 *       수직 벽이라 1층에서 다시 올라올 수 없다. 단상 위에는 벽이 없고, 바깥 벽과 배리어가 세 면을 감싼다.</li>
 *   <li>점령지: A, B, D, E 기본 점령지 (1층), C 작은 점령지 (성벽 위).</li>
 * </ul>
 * 치수와 블록은 아래 상수에서 바꾼다.
 */
public final class MapOne {
	// ===================== 높이 (1층 바닥 블록 = 0) =====================

	/** 바깥 벽 높이 (바닥 위 블록 수). 부활 구역 단상(6)보다 충분히 높게. 그 위는 배리어라 단상에서 맵 밖으로 나갈 수 없다. */
	static final int WALL_HEIGHT = 14;
	/** 바깥 벽 위 배리어가 올라가는 높이, 맵 안쪽을 비우는 높이. */
	static final int TOP = 40;
	/** 성벽(2층) 윗면 높이. 부활 구역 바닥과 같은 높이. */
	static final int RAMPART_HEIGHT = 6;

	// ===================== 평면 (절대 좌표) =====================

	/** 1층 본체 바닥 (벽 안쪽). A 원의 동쪽 끝(x 40)이 바깥 벽(x 42)에서 2블록 떨어진다. */
	static final int BODY_MIN_X = -41;
	static final int BODY_MAX_X = 41;
	static final int BODY_MIN_Z = -39;
	static final int BODY_MAX_Z = 39;
	/**
	 * 블루 부활 구역 자리 (본체 북쪽으로 튀어나옴): 부활 구역 x 18~40, z -63~-41과 그 앞 한 줄(z -40).
	 * 부활 구역 아래는 발코니를 지을 때 1층 바닥 바로 위까지 꽉 채워진다. 바깥 벽이 부활 구역 세 면에 바로 붙는다.
	 */
	static final int BLUE_WING_MIN_X = 18;
	static final int BLUE_WING_MAX_X = 40;
	static final int BLUE_WING_MIN_Z = -63;
	/** 레드 부활 구역 자리 (본체 남쪽으로 튀어나옴): 부활 구역 x -40~-18, z 41~63과 그 앞 한 줄(z 40). */
	static final int RED_WING_MIN_X = -40;
	static final int RED_WING_MAX_X = -18;
	static final int RED_WING_MAX_Z = 63;
	/** 성벽(2층)이 차지하는 z 범위 (x는 본체 전체). C 작은 점령지(반지름 7)가 들어간다. */
	static final int RAMPART_MIN_Z = -10;
	static final int RAMPART_MAX_Z = 10;
	/** 계단 x 범위: 북쪽 계단(B 서쪽, 성벽 북쪽 면), 남쪽 계단(D 동쪽, 성벽 남쪽 면). */
	static final int NORTH_STAIR_MIN_X = -41;
	static final int NORTH_STAIR_MAX_X = -27;
	static final int SOUTH_STAIR_MIN_X = 27;
	static final int SOUTH_STAIR_MAX_X = 41;

	/** 부활 포인트 (부활 구역 바닥 한가운데). 블루는 남쪽, 레드는 북쪽(본체 쪽)을 바라본다. */
	static final int BLUE_SPAWN_X = 29;
	static final int BLUE_SPAWN_Z = -52;
	static final int RED_SPAWN_X = -29;
	static final int RED_SPAWN_Z = 52;

	/** 맵을 지은 플레이어가 옮겨지는 곳: C(0, 0) 기둥 남쪽 성벽 위. */
	static final int ARRIVAL_X = 0;
	static final int ARRIVAL_Z = 4;

	/** 점령지 중심 (x, z, 높이, 종류). 설치 순서대로 이름이 A, B, C, D, E. */
	private record ZoneSpot(int x, int z, int height, ZoneType type) {
	}

	private static final ZoneSpot[] ZONES = {
			new ZoneSpot(29, -25, 0, ZoneType.NORMAL),               // A: 위쪽 1층, 블루 부활 구역과 같은 세로줄
			new ZoneSpot(-11, -25, 0, ZoneType.NORMAL),              // B: 위쪽 1층
			new ZoneSpot(0, 0, RAMPART_HEIGHT, ZoneType.SMALL),      // C: 성벽 위 2층, 작은 점령지
			new ZoneSpot(11, 25, 0, ZoneType.NORMAL),                // D: 아래쪽 1층
			new ZoneSpot(-29, 25, 0, ZoneType.NORMAL)};              // E: 아래쪽 1층, 레드 부활 구역과 같은 세로줄

	// ===================== 블록 =====================

	static final BlockState FLOOR = Blocks.SMOOTH_STONE.defaultBlockState();
	static final BlockState WALL = Blocks.STONE_BRICKS.defaultBlockState();
	static final BlockState RAMPART = Blocks.STONE_BRICKS.defaultBlockState();
	static final BlockState RAMPART_TOP = Blocks.POLISHED_ANDESITE.defaultBlockState();
	static final BlockState STAIR = Blocks.STONE_BRICK_STAIRS.defaultBlockState();

	private MapOne() {
	}

	/** 1층 바닥인 칸인지 (본체 + 부활 구역 아래 공간). */
	static boolean isFloor(int x, int z) {
		boolean body = x >= BODY_MIN_X && x <= BODY_MAX_X && z >= BODY_MIN_Z && z <= BODY_MAX_Z;
		boolean blueWing = x >= BLUE_WING_MIN_X && x <= BLUE_WING_MAX_X && z >= BLUE_WING_MIN_Z && z < BODY_MIN_Z;
		boolean redWing = x >= RED_WING_MIN_X && x <= RED_WING_MAX_X && z > BODY_MAX_Z && z <= RED_WING_MAX_Z;
		return body || blueWing || redWing;
	}

	/** 바깥 벽 칸인지: 바닥이 아니면서 바로 옆(대각선 포함)에 바닥이 있는 칸. */
	static boolean isWall(int x, int z) {
		if (isFloor(x, z)) {
			return false;
		}
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (isFloor(x + dx, z + dz)) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * 짓는다. 기존 점령지와 부활 포인트는 {@link MapBuilder}가 먼저 지운다.
	 *
	 * @param y0 1층 바닥 블록 높이
	 */
	static void build(MapBuilder builder, int y0) {
		ServerLevel level = builder.level();
		int minX = Math.min(BODY_MIN_X, RED_WING_MIN_X) - 1;
		int maxX = Math.max(BODY_MAX_X, BLUE_WING_MAX_X) + 1;
		int minZ = BLUE_WING_MIN_Z - 1;
		int maxZ = RED_WING_MAX_Z + 1;

		// 바닥, 안쪽 비우기, 바깥 벽 + 배리어
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				if (isFloor(x, z)) {
					builder.set(x, y0, z, FLOOR);
					builder.column(x, z, y0 + 1, y0 + TOP, MapBuilder.AIR);
				} else if (isWall(x, z)) {
					builder.column(x, z, y0, y0 + WALL_HEIGHT, WALL);
					builder.column(x, z, y0 + WALL_HEIGHT + 1, y0 + TOP, MapBuilder.BARRIER);
				}
			}
		}

		// 성벽 (2층)
		for (int x = BODY_MIN_X; x <= BODY_MAX_X; x++) {
			for (int z = RAMPART_MIN_Z; z <= RAMPART_MAX_Z; z++) {
				builder.column(x, z, y0 + 1, y0 + RAMPART_HEIGHT - 1, RAMPART);
				builder.set(x, y0 + RAMPART_HEIGHT, z, RAMPART_TOP);
			}
		}

		// 계단: 높이 h 칸이 성벽에서 (RAMPART_HEIGHT - h)칸 떨어져 있다. 맨 위 칸이 성벽에 붙는다.
		for (int h = 1; h <= RAMPART_HEIGHT; h++) {
			int northZ = RAMPART_MIN_Z - 1 - (RAMPART_HEIGHT - h);
			int southZ = RAMPART_MAX_Z + 1 + (RAMPART_HEIGHT - h);
			for (int x = NORTH_STAIR_MIN_X; x <= NORTH_STAIR_MAX_X; x++) {
				builder.column(x, northZ, y0 + 1, y0 + h - 1, RAMPART);
				builder.set(x, y0 + h, northZ, STAIR.setValue(StairBlock.FACING, Direction.SOUTH));
			}
			for (int x = SOUTH_STAIR_MIN_X; x <= SOUTH_STAIR_MAX_X; x++) {
				builder.column(x, southZ, y0 + 1, y0 + h - 1, RAMPART);
				builder.set(x, y0 + h, southZ, STAIR.setValue(StairBlock.FACING, Direction.NORTH));
			}
		}

		// 부활 구역 (발코니): 1층 바닥 블록 기준 6칸 위
		builder.spawn(ZoneTeam.BLUE, SpawnPoint.balcony(level.dimension(),
				builder.pos(BLUE_SPAWN_X, y0, BLUE_SPAWN_Z), Direction.SOUTH.toYRot()));
		builder.spawn(ZoneTeam.RED, SpawnPoint.balcony(level.dimension(),
				builder.pos(RED_SPAWN_X, y0, RED_SPAWN_Z), Direction.NORTH.toYRot()));

		// 맵을 지은 플레이어: C 기둥 남쪽 성벽 위 (시야 방향은 그대로)
		builder.arrival(ARRIVAL_X, y0 + RAMPART_HEIGHT + 1, ARRIVAL_Z);

		// 점령지 A ~ E
		for (ZoneSpot spot : ZONES) {
			builder.zone(builder.pos(spot.x(), y0 + spot.height(), spot.z()), spot.type());
		}
	}
}

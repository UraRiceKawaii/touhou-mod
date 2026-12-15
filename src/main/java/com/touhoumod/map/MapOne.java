package com.touhoumod.map;

import com.touhoumod.respawn.SpawnPoint;
import com.touhoumod.team.ZoneTeam;
import com.touhoumod.zone.ZoneType;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1번 맵. 맵 좌표: 중심 (0, 0), x는 동쪽 +, z는 남쪽 +, 높이 0 = 1층 바닥 블록. 180도 회전 대칭.
 * (명령어 /touhou map build 1은 맵 좌표 = 절대 x, z, 1층 바닥 = 내 발밑 블록 높이. 아이템은 클릭한 블록이 (0, 0).)
 *
 * <pre>
 *  z -51           ┌ 블루 부활 구역 x 15~33 ┐            ← 높이 6 단상, 블루 부활 포인트 (24, -42)
 *  z -33 ┌─────────┘                        └──┐
 *        │ L자 계단(북서)   B(0,-20)     A(24,-20) │  위쪽 1층 z -32 ~ -8
 *  z  -8 ├────────── 성벽 2층 (높이 6) ──────────┤
 *        │               C(0,0) 작은               │
 *  z   8 ├──────────────────────────────────────┤
 *        │ E(-24,20)     D(0,20)   L자 계단(남동) │  아래쪽 1층 z 8 ~ 32
 *  z  33 └──┐                        ┌─────────┘
 *  z  51    └ 레드 부활 구역 x -33~-15 ┘            ← 높이 6 단상, 레드 부활 포인트 (-24, 42)
 *        x -35                               x 35
 * </pre>
 *
 * <ul>
 *   <li>본체 바닥: x -35~35, z -32~32. 부활 구역 자리(블루 x 15~33, z -51~-33 / 레드 x -33~-15, z 33~51)까지 바닥을 깔고,
 *       부활 구역은 높이 6 단상으로 지어진다 (아래는 1층까지 꽉 참, 옆면은 수직 벽이라 1층에서 올라올 수 없음).</li>
 *   <li>성벽(2층): z -8~8을 가로지르는 높이 6 덩어리. 옆면은 수직 벽, 위 가장자리에 낮은 성가퀴가 드문드문 (C 원 안에는 없음).</li>
 *   <li>계단 (꺾이는 L자, 위쪽은 북서쪽 구석):
 *       첫 계단 x -22~-11, z -32~-20 (북쪽 벽에 붙음, 동쪽 x -11에서 올라 서쪽으로 높이 3까지, 입구가 B 쪽),
 *       층계참 x -35~-23, z -32~-20 (높이 3, 북서 구석),
 *       두 번째 계단 x -35~-23, z -19~-9 (서쪽 벽에 붙음, 남쪽으로 높이 6까지 올라 z -8 성벽 윗면과 이어짐).
 *       아래쪽 계단은 180도 돌린 모양 (남동쪽 구석). 4칸마다 1칸씩, 각 단 첫 줄은 계단 블록이라 걸어서 오른다.
 *       계단과 층계참 아래는 1층 바닥까지 꽉 차 있다.</li>
 *   <li>1층에는 엄폐물이 없다.</li>
 *   <li>경계: 바닥을 둘러싼 칸에 높이 12 벽, 그 위는 건축 높이 끝까지 배리어.</li>
 *   <li>점령지 A, B, D, E 기본 점령지 (1층), C 작은 점령지 (성벽 위). 지은 사람은 C 옆 성벽 위로 옮겨진다.</li>
 * </ul>
 * 치수와 블록은 아래 상수에서 바꾼다.
 */
public final class MapOne {
	// ===================== 높이 (1층 바닥 블록 = 0) =====================

	/** 바깥 벽 높이 (바닥 위 블록 수). 벽 위는 건축 높이 끝까지 배리어. */
	static final int WALL_HEIGHT = 12;
	/** 맵 안쪽을 비우는 높이 (바닥 위 블록 수). */
	static final int CLEAR_HEIGHT = 40;
	/** 성벽(2층) 윗면 블록 높이. 부활 구역 단상과 같은 높이. */
	static final int RAMPART_HEIGHT = 6;

	// ===================== 평면 (맵 좌표) =====================

	/** 1층 본체 바닥 (벽 안쪽). A 원의 동쪽 끝(x 33)이 바깥 벽(x 36)에서 2블록(x 34, 35) 떨어진다. */
	static final int BODY_MIN_X = -35;
	static final int BODY_MAX_X = 35;
	static final int BODY_MIN_Z = -32;
	static final int BODY_MAX_Z = 32;
	/** 블루 부활 구역 자리 (본체 북쪽 바깥). 19×19 단상이 그대로 들어간다. 레드는 180도 돌린 자리. */
	static final int BLUE_WING_MIN_X = 15;
	static final int BLUE_WING_MAX_X = 33;
	static final int BLUE_WING_MIN_Z = -51;
	/** 성벽(2층)이 차지하는 z 범위 -8 ~ 8 (x는 본체 전체). */
	static final int RAMPART_HALF_Z = 8;
	// 위쪽 L자 계단 (북서쪽 구석). 아래쪽은 180도 돌린 자리 (남동쪽 구석).
	/** 첫 계단: x FLIGHT1_LOW_X(-11, 높이 0쪽 입구) ~ FLIGHT1_HIGH_X(-22), z STAIR_NORTH_Z ~ LANDING_SOUTH_Z. 북쪽 벽에 붙음. */
	static final int FLIGHT1_LOW_X = -11;
	static final int FLIGHT1_HIGH_X = -22;
	/** 층계참: x BODY_MIN_X(-35) ~ LANDING_EAST_X(-23), z STAIR_NORTH_Z(-32) ~ LANDING_SOUTH_Z(-20). 높이 LANDING_HEIGHT. */
	static final int LANDING_EAST_X = -23;
	static final int STAIR_NORTH_Z = BODY_MIN_Z;
	static final int LANDING_SOUTH_Z = -20;
	static final int LANDING_HEIGHT = 3;
	// 두 번째 계단: x BODY_MIN_X ~ LANDING_EAST_X, z LANDING_SOUTH_Z + 1(-19) ~ 성벽 바로 앞(-9). 서쪽 벽에 붙음.
	/** 계단 한 단의 길이 (블록). 이 길이마다 1칸씩 올라간다. */
	static final int STAIR_RUN = 4;
	/** 성가퀴 간격 (블록). x를 이 수로 나눈 나머지가 2인 칸에 놓는다 (180도 대칭이 맞음). */
	static final int MERLON_SPACING = 4;

	/** 블루 부활 포인트 (부활 구역 바닥 한가운데, 남쪽을 바라봄). 레드는 (-24, 42), 북쪽. */
	static final int BLUE_SPAWN_X = 24;
	static final int BLUE_SPAWN_Z = -42;

	/** 맵을 지은 플레이어가 옮겨지는 곳: C(0, 0) 기둥 남쪽 성벽 위. */
	static final int ARRIVAL_X = 0;
	static final int ARRIVAL_Z = 3;

	/** 점령지 중심 (x, z, 높이, 종류). 설치 순서대로 이름이 A, B, C, D, E. */
	record ZoneSpot(int x, int z, int height, ZoneType type) {
	}

	static final ZoneSpot[] ZONES = {
			new ZoneSpot(24, -20, 0, ZoneType.NORMAL),               // A: 위쪽 1층, 블루 부활 구역과 같은 세로줄
			new ZoneSpot(0, -20, 0, ZoneType.NORMAL),                // B: 위쪽 1층
			new ZoneSpot(0, 0, RAMPART_HEIGHT, ZoneType.SMALL),      // C: 성벽 위 2층, 작은 점령지
			new ZoneSpot(0, 20, 0, ZoneType.NORMAL),                 // D: 아래쪽 1층
			new ZoneSpot(-24, 20, 0, ZoneType.NORMAL)};              // E: 아래쪽 1층, 레드 부활 구역과 같은 세로줄

	// ===================== 블록 =====================

	static final BlockState FLOOR = Blocks.SMOOTH_STONE.defaultBlockState();
	static final BlockState WALL = Blocks.STONE_BRICKS.defaultBlockState();
	static final BlockState RAMPART = Blocks.STONE_BRICKS.defaultBlockState();
	static final BlockState RAMPART_TOP = Blocks.POLISHED_ANDESITE.defaultBlockState();
	static final BlockState MERLON = Blocks.STONE_BRICKS.defaultBlockState();
	static final BlockState STAIR = Blocks.STONE_BRICK_STAIRS.defaultBlockState();

	private MapOne() {
	}

	// ===================== 모양 판정 (맵 좌표) =====================

	/** 1층 바닥인 칸인지 (본체 + 두 부활 구역 자리). */
	static boolean isFloor(int x, int z) {
		boolean body = x >= BODY_MIN_X && x <= BODY_MAX_X && z >= BODY_MIN_Z && z <= BODY_MAX_Z;
		return body || inBlueWing(x, z) || inBlueWing(-x, -z);
	}

	private static boolean inBlueWing(int x, int z) {
		return x >= BLUE_WING_MIN_X && x <= BLUE_WING_MAX_X && z >= BLUE_WING_MIN_Z && z < BODY_MIN_Z;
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

	/** 위쪽 L자 계단(첫 계단, 층계참, 두 번째 계단)이 차지하는 칸인지. 아래쪽 계단은 (-x, -z)로 확인. */
	static boolean inNorthStair(int x, int z) {
		boolean flight1 = x >= FLIGHT1_HIGH_X && x <= FLIGHT1_LOW_X && z >= STAIR_NORTH_Z && z <= LANDING_SOUTH_Z;
		boolean landing = x >= BODY_MIN_X && x <= LANDING_EAST_X && z >= STAIR_NORTH_Z && z <= LANDING_SOUTH_Z;
		boolean flight2 = x >= BODY_MIN_X && x <= LANDING_EAST_X && z > LANDING_SOUTH_Z && z < -RAMPART_HALF_Z;
		return flight1 || landing || flight2;
	}

	private static double sq(double v) {
		return v * v;
	}

	// ===================== 짓기 =====================

	/**
	 * 짓는다. 기존 점령지, 부활 포인트, 전에 지은 맵은 {@link GameMaps}가 먼저 지운다.
	 *
	 * @param y0 1층 바닥 블록 높이
	 */
	static void build(MapBuilder builder, int y0) {
		ServerLevel level = builder.level();
		int top = level.getMaxY();

		// 바닥, 안쪽 비우기, 바깥 벽 + 배리어 (건축 높이 끝까지)
		for (int x = BODY_MIN_X - 1; x <= BODY_MAX_X + 1; x++) {
			for (int z = BLUE_WING_MIN_Z - 1; z <= -BLUE_WING_MIN_Z + 1; z++) {
				if (isFloor(x, z)) {
					builder.set(x, y0, z, FLOOR);
					builder.column(x, z, y0 + 1, y0 + CLEAR_HEIGHT, MapBuilder.AIR);
				} else if (isWall(x, z)) {
					builder.column(x, z, y0, y0 + WALL_HEIGHT, WALL);
					builder.column(x, z, y0 + WALL_HEIGHT + 1, top, MapBuilder.BARRIER);
				}
			}
		}

		// 성벽 (2층): 옆면 수직, 윗면은 다른 블록
		for (int x = BODY_MIN_X; x <= BODY_MAX_X; x++) {
			for (int z = -RAMPART_HALF_Z; z <= RAMPART_HALF_Z; z++) {
				builder.column(x, z, y0 + 1, y0 + RAMPART_HEIGHT - 1, RAMPART);
				builder.set(x, y0 + RAMPART_HEIGHT, z, RAMPART_TOP);
			}
		}

		// 성가퀴: 성벽 북쪽, 남쪽 가장자리 윗면에 1칸짜리를 드문드문. 계단이 붙는 곳과 C 원 안은 비운다.
		ZoneSpot c = ZONES[2];
		for (int x = BODY_MIN_X + 1; x <= BODY_MAX_X - 1; x++) {
			if (Math.floorMod(x, MERLON_SPACING) != 2) {
				continue;
			}
			for (int z : new int[] {-RAMPART_HALF_Z, RAMPART_HALF_Z}) {
				boolean stairJoin = z < 0 ? inNorthStair(x, z - 1) : inNorthStair(-x, -z - 1);
				boolean inC = Math.round(Math.sqrt(sq(x - c.x()) + sq(z - c.z()))) <= c.type().radius();
				if (!stairJoin && !inC) {
					builder.set(x, y0 + RAMPART_HEIGHT + 1, z, MERLON);
				}
			}
		}

		// L자 계단 (위쪽 + 180도 대칭). 아래는 1층 바닥까지 꽉 채운다. 각 단 첫 줄은 계단 블록이라 걸어서 오른다.
		// 첫 계단: 동쪽 입구(x -11)에서 서쪽으로 STAIR_RUN칸마다 1칸씩, 층계참 높이(3)까지.
		for (int x = FLIGHT1_LOW_X; x >= FLIGHT1_HIGH_X; x--) {
			int i = FLIGHT1_LOW_X - x;
			int h = Math.min(LANDING_HEIGHT, i / STAIR_RUN + 1);
			boolean front = i % STAIR_RUN == 0;
			for (int z = STAIR_NORTH_Z; z <= LANDING_SOUTH_Z; z++) {
				stairColumn(builder, x, z, y0, h, front, Direction.WEST);
				stairColumn(builder, -x, -z, y0, h, front, Direction.EAST);
			}
		}
		// 층계참: 높이 3의 평평한 바닥 (구석).
		for (int x = BODY_MIN_X; x <= LANDING_EAST_X; x++) {
			for (int z = STAIR_NORTH_Z; z <= LANDING_SOUTH_Z; z++) {
				stairColumn(builder, x, z, y0, LANDING_HEIGHT, false, Direction.SOUTH);
				stairColumn(builder, -x, -z, y0, LANDING_HEIGHT, false, Direction.NORTH);
			}
		}
		// 두 번째 계단: 층계참에서 남쪽으로 성벽 바로 앞까지 올라 성벽 윗면(높이 6)과 이어진다.
		for (int z = LANDING_SOUTH_Z + 1; z < -RAMPART_HALF_Z; z++) {
			int i = z - (LANDING_SOUTH_Z + 1);
			int h = Math.min(RAMPART_HEIGHT, LANDING_HEIGHT + i / STAIR_RUN + 1);
			boolean front = i % STAIR_RUN == 0;
			for (int x = BODY_MIN_X; x <= LANDING_EAST_X; x++) {
				stairColumn(builder, x, z, y0, h, front, Direction.SOUTH);
				stairColumn(builder, -x, -z, y0, h, front, Direction.NORTH);
			}
		}

		// 부활 구역 (높이 6 단상): 1층 바닥 블록 기준 6칸 위
		builder.spawn(ZoneTeam.BLUE, SpawnPoint.balcony(level.dimension(),
				builder.pos(BLUE_SPAWN_X, y0, BLUE_SPAWN_Z), Direction.SOUTH.toYRot()));
		builder.spawn(ZoneTeam.RED, SpawnPoint.balcony(level.dimension(),
				builder.pos(-BLUE_SPAWN_X, y0, -BLUE_SPAWN_Z), Direction.NORTH.toYRot()));

		// 맵을 지은 플레이어: C 기둥 남쪽 성벽 위 (시야 방향은 그대로)
		builder.arrival(ARRIVAL_X, y0 + RAMPART_HEIGHT + 1, ARRIVAL_Z);

		// 점령지 A ~ E
		for (ZoneSpot spot : ZONES) {
			builder.zone(builder.pos(spot.x(), y0 + spot.height(), spot.z()), spot.type());
		}
	}

	/** 계단 한 칸: 높이 h까지 채우고, 단의 첫 줄(front)이면 맨 위를 계단 블록(오르는 방향 up)으로. */
	private static void stairColumn(MapBuilder builder, int x, int z, int y0, int h, boolean front, Direction up) {
		builder.column(x, z, y0 + 1, y0 + h - 1, RAMPART);
		builder.set(x, y0 + h, z, front ? STAIR.setValue(StairBlock.FACING, up) : RAMPART);
	}
}

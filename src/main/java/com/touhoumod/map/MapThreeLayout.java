package com.touhoumod.map;

import java.util.ArrayList;
import java.util.List;

/**
 * 3번 맵 "지옥 나선"의 평면 계산 (마인크래프트 코드 없음: 위에서 본 그림으로 따로 확인할 수 있게).
 * 칸마다 구역, 바닥 높이, 벽 여부와 높이를 정한다. 블록과 장식은 {@link MapThree}.
 *
 * <p>좌표: 맵 중심 (0, 0), x 동쪽 +, z 남쪽 +. 각도 φ는 동쪽 0도, 남쪽 90도. 칸 (x, z)는 점 (x, z)로 본다
 * (그래서 (x, z) → (-x, -z) 180도 회전이 칸끼리 맞는다).
 *
 * <ul>
 *   <li>경계 함수 E(p) = 11 + 44 × max(0, 1 - p / 1.5)^1.7.</li>
 *   <li>블루 나선: p 0 ~ 1, 각도 90° - 360°p, 반지름 E(p + 0.5) 이상 E(p) 미만. p = 0이 남쪽 입구.
 *       레드 나선은 180도 돌린 것 (각도 -90° - 360°p, 북쪽 입구). 위에서 보면 입구에서 동쪽(블루)/서쪽(레드)으로
 *       반시계 방향으로 감겨 들어간다.</li>
 *   <li>반지름 16 안은 C 광장 (높이 0). 두 나선의 안쪽 가장자리 아래 남는 틈(반지름 E(1) 안쪽)도 광장으로 친다.</li>
 *   <li>나선은 한 바퀴씩이라 바깥 가장자리가 반지름 55에서 33까지 줄어든다. 반지름 55 원 안의 남는 곳은
 *       바깥 테두리 높이까지 꽉 찬 바위({@link Region#ROCK}): 위에서 보면 원형.</li>
 *   <li>바닥: p 0(높이 8)에서 {@link #FLAT_FROM_P}(높이 0, 안쪽 가장자리가 광장에 닿는 곳)까지 일정하게 내려가고
 *       그 뒤는 평평. 반 칸 단위.</li>
 *   <li>거점 원 자리: 원(반지름 + {@link #ZONE_WIDEN}) 안은 그 거점 나선으로 바꾸고(길을 둥글게 넓힘) 평평하게,
 *       바깥 {@link #ZONE_BLEND}칸은 경사로와 섞어 이어 붙인다.</li>
 *   <li>나선 사이 벽: 블루와 레드 칸이 맞닿으면(옆 4칸) 중심에서 먼 쪽 칸이 벽 (두께 1, 180도 대칭, 대각선 틈 없음).
 *       높이는 양쪽 바닥 중 높은 쪽 + {@link #WALL_RISE}, 부활 단상 근처는 단상보다 {@link #SPAWN_WALL_CLEARANCE} 높게.</li>
 *   <li>부활 단상 (19×19): 블루는 동쪽 끝이 블루 입구(x = 0) 바로 서쪽, 북쪽 끝이 그 아래 레드 나선 바깥 가장자리에
 *       닿는 자리 (겹치는 칸은 단상 우선, 틈 없음). 레드는 180도 돌린 자리.</li>
 * </ul>
 */
final class MapThreeLayout {
	// ===================== 모양 =====================

	/** 경계 함수 계수: E(p) = E_INNER + E_SPAN × max(0, 1 - p / E_DECAY)^E_POWER. */
	static final double E_INNER = 11;
	static final double E_SPAN = 44;
	static final double E_DECAY = 1.5;
	static final double E_POWER = 1.7;
	/** C 광장 반지름 (블록). */
	static final int PLAZA_RADIUS = 16;
	/** 맵 원 반지름. 이 밖은 바깥 테두리. */
	static final int OUTER_RADIUS = 55;

	// ===================== 높이 (C 광장 바닥 = 0) =====================

	/** 나선 입구(p = 0) 바닥 높이. */
	static final int ENTRANCE_HEIGHT = 8;
	/** 이 p부터 바닥 높이 0 (나선 안쪽 가장자리가 광장 쪽 빈 곳에 닿기 시작하는 곳 E(p + 0.5) = E(1)). */
	static final double FLAT_FROM_P = 0.5;
	/** 나선 사이 벽: 양쪽 바닥 중 높은 쪽보다 이만큼 높다. */
	static final int WALL_RISE = 5;
	/** 바깥 바위와 테두리 담장 높이 (위는 배리어). */
	static final int ROCK_HEIGHT = 20;
	/** 부활 단상 바닥은 블루 입구 바닥보다 이만큼 높다 (= RespawnConfig.BALCONY_FLOOR_HEIGHT). */
	static final int SPAWN_RISE = 6;
	static final int SPAWN_SIZE = 19;
	/** 부활 단상에서 이 칸 수 안의 나선 사이 벽은 단상 바닥보다 SPAWN_WALL_CLEARANCE 높게 (벽 위로 못 내려가게). */
	static final int SPAWN_GUARD = 3;
	static final int SPAWN_WALL_CLEARANCE = 4;

	// ===================== 거점 =====================

	/** 기본 점령지, 작은 점령지 반지름 (ZoneType.NORMAL, SMALL과 같게). */
	static final int ZONE_RADIUS = 9;
	static final int SMALL_ZONE_RADIUS = 6;
	/** 거점 원 반지름보다 이만큼 넓게 길을 넓히고 평평하게. */
	static final double ZONE_WIDEN = 1.5;
	/** 그 바깥 이 칸 수 동안 경사로와 섞는다. */
	static final double ZONE_BLEND = 5;
	/** 거점 위치 (나선의 p). A, E는 입구 쪽, D, B는 안쪽. */
	static final double OUTER_ZONE_P = 0.06;
	static final double INNER_ZONE_P = 0.375;

	/** 그리드 반 크기: 맵 좌표 -HALF ~ HALF. 바깥 테두리 한 줄까지. */
	static final int HALF = OUTER_RADIUS + 2;

	enum Region {
		/** 맵 밖 (아무것도 안 함). */
		OUTSIDE,
		/** 맵 원을 두른 테두리 담장 (위는 배리어). */
		BOUNDARY,
		/** 나선 바깥 남는 곳을 채운 바위. */
		ROCK,
		PLAZA,
		BLUE,
		RED,
		SPAWN
	}

	/**
	 * 거점 하나.
	 *
	 * @param blueArm 블루 나선 위인지 (C는 false, 광장)
	 * @param height  원 바닥 높이 (블록)
	 */
	record Zone(String name, boolean blueArm, int x, int z, int height, int radius) {
		boolean onArm() {
			return radius == ZONE_RADIUS;
		}
	}

	/** 부활 단상 (x1 ~ x2, z1 ~ z2), 단상 아래 기준 높이 base (단상 바닥 = base + SPAWN_RISE), 바라보는 yaw. */
	record Spawn(int x1, int x2, int z1, int z2, int base, float yaw) {
		int centerX() {
			return (x1 + x2) / 2;
		}

		int centerZ() {
			return (z1 + z2) / 2;
		}

		boolean contains(int x, int z) {
			return x >= x1 && x <= x2 && z >= z1 && z <= z2;
		}
	}

	private final int size = 2 * HALF + 1;
	private final Region[][] region = new Region[size][size];
	private final double[][] armP = new double[size][size];
	/** 바닥 높이 (반 칸 단위). 바위는 ROCK_HEIGHT × 2. */
	private final int[][] half = new int[size][size];
	private final boolean[][] wall = new boolean[size][size];
	private final int[][] wallTop = new int[size][size];
	private final List<Zone> zones = new ArrayList<>();
	private Spawn blueSpawn;
	private Spawn redSpawn;

	private static MapThreeLayout cached;

	/** 계산 결과 (한 번만 계산). */
	static MapThreeLayout get() {
		if (cached == null) {
			cached = new MapThreeLayout();
		}
		return cached;
	}

	private MapThreeLayout() {
		computeZones();
		assignRegions();
		widenZones();
		placeSpawns();
		computeHeights();
		computeWalls();
		markBoundary();
	}

	// ===================== 수식 =====================

	static double e(double p) {
		return E_INNER + E_SPAN * Math.pow(Math.max(0, 1 - p / E_DECAY), E_POWER);
	}

	/** 나선 p의 바닥 높이 (블록, 소수). */
	static double slopeHeight(double p) {
		return ENTRANCE_HEIGHT * Math.max(0, 1 - p / FLAT_FROM_P);
	}

	private static double frac(double v) {
		return v - Math.floor(v);
	}

	/** 블루 나선에서 각도 φ(도)의 p (0 ~ 1). 레드는 {@link #redP}. */
	static double blueP(double phiDeg) {
		return frac((90 - phiDeg) / 360);
	}

	static double redP(double phiDeg) {
		return frac((-90 - phiDeg) / 360);
	}

	// ===================== 계산 =====================

	private void computeZones() {
		Zone a = armZone("A", OUTER_ZONE_P);
		Zone d = armZone("D", INNER_ZONE_P);
		// 이름 순서 A, B, C, D, E (설치 순서 = 이름). B, E는 D, A를 180도 돌린 자리 (레드 나선).
		zones.add(a);
		zones.add(new Zone("B", false, -d.x(), -d.z(), d.height(), ZONE_RADIUS));
		zones.add(new Zone("C", false, 0, 0, 0, SMALL_ZONE_RADIUS));
		zones.add(d);
		zones.add(new Zone("E", false, -a.x(), -a.z(), a.height(), ZONE_RADIUS));
	}

	/** 블루 나선 p 위치, 길 폭 가운데의 거점. */
	private static Zone armZone(String name, double p) {
		double phi = Math.toRadians(90 - 360 * p);
		double r = (e(p) + e(p + 0.5)) / 2;
		int x = (int) Math.round(r * Math.cos(phi));
		int z = (int) Math.round(r * Math.sin(phi));
		return new Zone(name, true, x, z, (int) Math.round(slopeHeight(p)), ZONE_RADIUS);
	}

	private void assignRegions() {
		double plazaGap = e(1.0) + 0.5;
		for (int x = -HALF; x <= HALF; x++) {
			for (int z = -HALF; z <= HALF; z++) {
				double r = Math.sqrt((double) x * x + (double) z * z);
				Region reg;
				double p = 0;
				if (r > OUTER_RADIUS) {
					reg = Region.OUTSIDE;
				} else if (r < PLAZA_RADIUS) {
					reg = Region.PLAZA;
				} else {
					double phi = Math.toDegrees(Math.atan2(z, x));
					double pb = blueP(phi);
					double pr = redP(phi);
					if (r >= e(pb + 0.5) && r < e(pb)) {
						reg = Region.BLUE;
						p = pb;
					} else if (r >= e(pr + 0.5) && r < e(pr)) {
						reg = Region.RED;
						p = pr;
					} else {
						reg = r < plazaGap ? Region.PLAZA : Region.ROCK;
					}
				}
				region[x + HALF][z + HALF] = reg;
				armP[x + HALF][z + HALF] = p;
			}
		}
	}

	/** 거점 원 자리를 그 거점 나선으로 바꾼다 (길을 둥글게 넓힘). */
	private void widenZones() {
		for (Zone zone : zones) {
			if (!zone.onArm()) {
				continue;
			}
			Region arm = zone.blueArm() ? Region.BLUE : Region.RED;
			forDisk(zone, zone.radius() + ZONE_WIDEN, (x, z) -> {
				if (regionAt(x, z) != Region.PLAZA && regionAt(x, z) != Region.OUTSIDE) {
					region[x + HALF][z + HALF] = arm;
				}
			});
		}
	}

	private interface Cell {
		void accept(int x, int z);
	}

	private static void forDisk(Zone zone, double radius, Cell cell) {
		int r = (int) Math.ceil(radius);
		for (int x = zone.x() - r; x <= zone.x() + r; x++) {
			for (int z = zone.z() - r; z <= zone.z() + r; z++) {
				if (Math.abs(x) <= HALF && Math.abs(z) <= HALF && dist(x, z, zone) <= radius) {
					cell.accept(x, z);
				}
			}
		}
	}

	private static double dist(int x, int z, Zone zone) {
		return Math.sqrt(sq(x - zone.x()) + sq(z - zone.z()));
	}

	private static double sq(double v) {
		return v * v;
	}

	/**
	 * 블루 부활 단상: 동쪽 끝 x = -1 (블루 입구 x = 0 바로 서쪽), 북쪽 끝은 그 아래 레드 나선 바깥 가장자리에 닿게
	 * (단상의 각 세로줄에서 레드 칸이 가장 남쪽인 곳 중 가장 북쪽 + 1. 다른 줄은 레드와 겹치고 단상 우선).
	 */
	private void placeSpawns() {
		int x2 = -1;
		int x1 = x2 - SPAWN_SIZE + 1;
		int zNorth = Integer.MAX_VALUE;
		for (int x = x1; x <= x2; x++) {
			int edge = Integer.MIN_VALUE;
			for (int z = 1; z <= HALF; z++) {
				if (regionAt(x, z) == Region.RED) {
					edge = z;
				}
			}
			zNorth = Math.min(zNorth, edge + 1);
		}
		blueSpawn = new Spawn(x1, x2, zNorth, zNorth + SPAWN_SIZE - 1, ENTRANCE_HEIGHT, -135f); // 북동
		redSpawn = new Spawn(-x2, -x1, -(zNorth + SPAWN_SIZE - 1), -zNorth, ENTRANCE_HEIGHT, 45f); // 남서
		for (int x = -HALF; x <= HALF; x++) {
			for (int z = -HALF; z <= HALF; z++) {
				if (blueSpawn.contains(x, z) || redSpawn.contains(x, z)) {
					region[x + HALF][z + HALF] = Region.SPAWN;
				}
			}
		}
	}

	private void computeHeights() {
		for (int x = -HALF; x <= HALF; x++) {
			for (int z = -HALF; z <= HALF; z++) {
				Region reg = regionAt(x, z);
				int h = switch (reg) {
					case BLUE, RED -> armHalf(x, z, reg);
					case SPAWN -> 2 * ENTRANCE_HEIGHT;
					case ROCK, BOUNDARY -> 2 * ROCK_HEIGHT;
					default -> 0;
				};
				half[x + HALF][z + HALF] = h;
			}
		}
	}

	/** 나선 칸의 바닥 높이 (반 칸): 경사로, 거점 원 근처는 평평하게 / 섞어서. */
	private int armHalf(int x, int z, Region reg) {
		double natural = 2 * slopeHeight(armP[x + HALF][z + HALF]);
		double flatEdge = ZONE_RADIUS + ZONE_WIDEN;
		for (Zone zone : zones) {
			if (!zone.onArm() || zone.blueArm() != (reg == Region.BLUE)) {
				continue;
			}
			double d = dist(x, z, zone);
			if (d <= flatEdge) {
				return 2 * zone.height();
			}
			if (d < flatEdge + ZONE_BLEND) {
				double t = (d - flatEdge) / ZONE_BLEND;
				return (int) Math.round(2 * zone.height() * (1 - t) + natural * t);
			}
		}
		return (int) Math.round(natural);
	}

	private void computeWalls() {
		int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
		int spawnFloor = ENTRANCE_HEIGHT + SPAWN_RISE;
		for (int x = -HALF + 1; x < HALF; x++) {
			for (int z = -HALF + 1; z < HALF; z++) {
				Region reg = regionAt(x, z);
				if (reg != Region.BLUE && reg != Region.RED) {
					continue;
				}
				Region other = reg == Region.BLUE ? Region.RED : Region.BLUE;
				double r = sq(x) + sq(z);
				int top = floorBlocks(x, z);
				boolean isWall = false;
				for (int[] d : dirs) {
					int nx = x + d[0];
					int nz = z + d[1];
					if (regionAt(nx, nz) == other) {
						top = Math.max(top, floorBlocks(nx, nz));
						if (sq(nx) + sq(nz) < r) {
							isWall = true;
						}
					}
				}
				if (!isWall) {
					continue;
				}
				int wt = top + WALL_RISE;
				if (nearSpawn(x, z, SPAWN_GUARD)) {
					wt = Math.max(wt, spawnFloor + SPAWN_WALL_CLEARANCE);
				}
				wall[x + HALF][z + HALF] = true;
				wallTop[x + HALF][z + HALF] = wt;
			}
		}
	}

	private void markBoundary() {
		for (int x = -HALF; x <= HALF; x++) {
			for (int z = -HALF; z <= HALF; z++) {
				if (regionAt(x, z) != Region.OUTSIDE) {
					continue;
				}
				boolean touches = false;
				for (int dx = -1; dx <= 1 && !touches; dx++) {
					for (int dz = -1; dz <= 1; dz++) {
						Region n = regionAt(x + dx, z + dz);
						if (n != Region.OUTSIDE && n != Region.BOUNDARY) {
							touches = true;
							break;
						}
					}
				}
				if (touches) {
					region[x + HALF][z + HALF] = Region.BOUNDARY;
					half[x + HALF][z + HALF] = 2 * ROCK_HEIGHT;
				}
			}
		}
	}

	boolean nearSpawn(int x, int z, int distance) {
		for (Spawn s : new Spawn[] {blueSpawn, redSpawn}) {
			if (x >= s.x1() - distance && x <= s.x2() + distance && z >= s.z1() - distance && z <= s.z2() + distance) {
				return true;
			}
		}
		return false;
	}

	// ===================== 조회 =====================

	static boolean inGrid(int x, int z) {
		return Math.abs(x) <= HALF && Math.abs(z) <= HALF;
	}

	Region regionAt(int x, int z) {
		return inGrid(x, z) ? region[x + HALF][z + HALF] : Region.OUTSIDE;
	}

	/** 바닥 높이 (반 칸 단위). */
	int halfAt(int x, int z) {
		return inGrid(x, z) ? half[x + HALF][z + HALF] : 0;
	}

	/** 바닥 높이를 블록으로 올림 (반 블록이면 그 블록 칸까지). */
	int floorBlocks(int x, int z) {
		return (halfAt(x, z) + 1) / 2;
	}

	boolean isWall(int x, int z) {
		return inGrid(x, z) && wall[x + HALF][z + HALF];
	}

	int wallTopAt(int x, int z) {
		return inGrid(x, z) ? wallTop[x + HALF][z + HALF] : 0;
	}

	/** 나선 칸인지 (벽 포함). */
	boolean isArm(int x, int z) {
		Region r = regionAt(x, z);
		return r == Region.BLUE || r == Region.RED;
	}

	/** 걸어 다닐 수 있는 칸 (나선 바닥(벽 아님), 광장). */
	boolean isWalkable(int x, int z) {
		Region r = regionAt(x, z);
		return r == Region.PLAZA || (isArm(x, z) && !isWall(x, z));
	}

	List<Zone> zones() {
		return zones;
	}

	Spawn blueSpawn() {
		return blueSpawn;
	}

	Spawn redSpawn() {
		return redSpawn;
	}

	/** 거점 원(반지름 + margin) 안인지. */
	boolean inAnyZone(int x, int z, double margin) {
		for (Zone zone : zones) {
			if (dist(x, z, zone) <= zone.radius() + margin) {
				return true;
			}
		}
		return false;
	}
}

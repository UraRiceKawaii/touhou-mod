package com.touhoumod.map;

import com.touhoumod.respawn.SpawnPoint;
import com.touhoumod.team.ZoneTeam;
import com.touhoumod.zone.ZoneType;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import static com.touhoumod.map.MirrorBuilder.pick;

/**
 * 2번 맵 "하쿠레이 신사". 맵 좌표: 중심 (0, 0), x는 동쪽 +, z는 남쪽 +, 높이 0 = 1층 바닥 블록.
 * x = 0 기준 좌우(거울) 대칭: 코드는 서쪽 절반(x &lt;= 0)만 적고 {@link MirrorBuilder}가 동쪽에도 놓는다.
 * (명령어 /touhou map build 2는 맵 좌표 = 절대 x, z, 1층 바닥 = 내 발밑 블록 높이. 아이템은 클릭한 블록이 (0, 0).)
 *
 * <pre>
 *  z -25 ┌──────────────── 2층 옆뜰 (높이 4) ─┬ 3층 단 (높이 8, x -12~12) ┬──── 2층 옆뜰 ────────┐
 *        │ 신목     B(-32,-14)   옆계단 → │   신당 C(0,-15) 작은 점령지   │ ← 옆계단  D(32,-14) 신목 │
 *  z  -3 ├─수직 돌벽──[1→2 계단 x-48~-24]─┴── 중앙 큰 계단 x -8~8 ──────┴─[1→2 계단]──수직 돌벽──┤
 *  z   7 │                                     (z -6 높이 8 → z 10 높이 0)                         │
 *        │ 자갈 마당   A(-32,17)        담장│ 참배로 x -4~4 │담장        E(32,17)   자갈 마당   │
 *  z  27 └──────┬ 블루 부활 구역 ┬────────── 큰 도리이 (z 26) ──────────┬ 레드 부활 구역 ┬──────┘
 *  z  46        └ x -41 ~ -23    ┘                                       └ x 23 ~ 41      ┘
 *        x -55                                                                              x 55
 * </pre>
 *
 * <ul>
 *   <li>2층 옆뜰: x 전체, z -25 ~ -3을 높이 4까지 채운 단. 남쪽 면은 수직 돌벽 (1층에서 못 오름, 뛰어내리기만).</li>
 *   <li>3층 단: x -12 ~ 12, z -25 ~ -6, 높이 8. 위에 벽 없는 신당 (마루 높이 9, 지붕은 마루 위 6칸부터).</li>
 *   <li>계단 (모두 아래까지 꽉 참, 반 칸씩 오르므로 점프 없이 걷는다):
 *       1→2 계단 x -48 ~ -24 (z 7 높이 0 → z -3 높이 4), 2→3 옆 계단 x -18 ~ -12, z -18 ~ -12 (서쪽 4 → 동쪽 8),
 *       3→1 중앙 큰 계단 x -8 ~ 8 (z -6 높이 8 → z 10 높이 0). 큰 계단과 2층이 닿는 z -5 ~ -3에는
 *       2층에서 큰 계단으로 옆으로 올라서는 작은 계단 (x -12 ~ -9, 동쪽 대칭).</li>
 *   <li>참배로: x -4 ~ 4, z 10 ~ 27 돌길. 양옆 x ±5에 높이 2 담장과 기와, 한쪽에 통로 두 개. 남쪽 끝 큰 도리이, 계단 아래 작은 도리이.</li>
 *   <li>경계: 바닥을 둘러싼 한 줄에 높이 {@link #BOUNDARY_HEIGHT} 담장 (아래 돌, 위 흰 흙벽, 맨 위 검은 기와).
 *       담장 위와 담장 바깥 한 줄은 건축 높이 끝까지 배리어.</li>
 *   <li>부활 구역: 본체 남쪽 바깥 19×19, 높이 6 단상 (옆면 수직 벽, 1층에서 못 올라옴).</li>
 *   <li>장식은 점령지 원(반지름 + 1), 계단, 참배로 가운데에 두지 않는다 ({@link #decorOk}). 어기면 짓고 나서 문제로 알린다.</li>
 * </ul>
 * 치수, 장식 위치, 블록은 아래 상수에서 바꾼다.
 */
public final class MapTwo {
	// ===================== 높이 (1층 바닥 블록 = 0) =====================

	/** 2층 옆뜰 윗면 블록 높이. */
	static final int UPPER_HEIGHT = 4;
	/** 3층 단 윗면 블록 높이. */
	static final int TERRACE_HEIGHT = 8;
	/** 신당 마루 블록 높이 (단 위 1칸). C 점령지가 여기 놓인다. */
	static final int HALL_FLOOR_HEIGHT = TERRACE_HEIGHT + 1;
	/** 신당 기둥 높이 (마루 위로 보이는 칸 수, 들보 포함). 처음 5칸의 1.5배를 올림. */
	static final int HALL_PILLAR_HEIGHT = 8;
	/** 신당 기둥 위 가로 들보 높이. 들보 아래로 HALL_PILLAR_HEIGHT - 1칸이 트여 있다. */
	static final int HALL_BEAM_HEIGHT = HALL_FLOOR_HEIGHT + HALL_PILLAR_HEIGHT;
	/** 지붕 처마 높이 (들보 바로 위). */
	static final int ROOF_BASE_HEIGHT = HALL_BEAM_HEIGHT + 1;
	/** 처마에서 용마루까지 줄마다 올라가는 높이 (0 = 처마 끝 줄). 한 줄에 1칸 이하로만 올라야 지붕에 틈이 없다. */
	static final int[] ROOF_PROFILE = {0, 0, 1, 1, 2, 3, 3, 4, 5, 6, 7};
	/** 맵 안쪽을 비우는 높이 (바닥 위 블록 수). */
	static final int CLEAR_HEIGHT = 40;
	/** 경계 담장 높이 (바닥 위 블록 수, 맨 위 기와 포함). 위는 건축 높이 끝까지 배리어. */
	static final int BOUNDARY_HEIGHT = 12;
	/** 경계 담장 아래 돌 부분의 윗칸 높이. 그 위 ~ BOUNDARY_HEIGHT - 1은 흰 흙벽. */
	static final int BOUNDARY_STONE_TOP = 3;

	// ===================== 평면 (맵 좌표, 서쪽 기준. 동쪽은 거울) =====================

	/** 본체: x -55 ~ 55, z -25 ~ 27. */
	static final int BODY_HALF_X = 55;
	static final int BODY_MIN_Z = -25;
	static final int BODY_MAX_Z = 27;
	/** 2층 옆뜰 남쪽 끝 (수직 돌벽). 1층은 그 다음 줄부터. */
	static final int UPPER_SOUTH_Z = -3;
	/** 3층 단: x -12 ~ 12, z BODY_MIN_Z ~ -6. */
	static final int TERRACE_HALF_X = 12;
	static final int TERRACE_SOUTH_Z = -6;

	/** 신당 마루: x -9 ~ 9, z -24 ~ -6. 가장자리 한 줄은 반 블록. */
	static final int HALL_HALF_X = 9;
	static final int HALL_NORTH_Z = -24;
	static final int HALL_SOUTH_Z = -6;
	/**
	 * 신당 기둥 (서쪽 + 가운데 줄. 동쪽은 거울): 네 모서리, 북쪽 변 가운데, 동서 변 가운데.
	 * 남쪽 변 가운데 (0, -6)는 큰 계단에서 올라오는 길 한가운데라 비워 둔다.
	 */
	static final int[][] HALL_PILLARS = {{-9, -24}, {-9, -6}, {0, -24}, {-9, -15}};
	/** 지붕: x -11 ~ 11, z -25 ~ -4 (마루보다 2칸씩 내밈, 북쪽은 본체 끝까지 1칸). 용마루는 동서 방향. */
	static final int ROOF_HALF_X = 11;
	static final int ROOF_NORTH_Z = -25;
	static final int ROOF_SOUTH_Z = -4;
	/** 새전함: x -1 ~ 1, z -7 (C 원 바깥, 마루 앞쪽 끝). */
	static final int SAISEN_HALF_X = 1;
	static final int SAISEN_Z = -7;
	/** 시메나와: 앞쪽 들보 아래 x -4 ~ 4. 가운데에 큰 방울. */
	static final int SHIMENAWA_HALF_X = 4;

	/** 1→2 계단 (서쪽): x -48 ~ -24, z LOW_STAIR_SOUTH_Z(높이 0) → UPPER_SOUTH_Z(높이 4). */
	static final int LOW_STAIR_WEST_X = -48;
	static final int LOW_STAIR_EAST_X = -24;
	static final int LOW_STAIR_SOUTH_Z = 7;
	/** 2→3 옆 계단 (서쪽): x -18(높이 4) ~ -12(3층 단 가장자리, 높이 8), z -18 ~ -12. */
	static final int SIDE_STAIR_WEST_X = -18;
	static final int SIDE_STAIR_NORTH_Z = -18;
	static final int SIDE_STAIR_SOUTH_Z = -12;
	/** 3→1 중앙 큰 계단: x -8 ~ 8, z TERRACE_SOUTH_Z(높이 8) → GRAND_SOUTH_Z(높이 0). 한 줄에 반 칸씩 내려간다. */
	static final int GRAND_HALF_X = 8;
	static final int GRAND_SOUTH_Z = 10;
	/** 2층 → 큰 계단 옆 계단: x CROSS_WEST_X ~ -GRAND_HALF_X - 1, z TERRACE_SOUTH_Z + 1 ~ UPPER_SOUTH_Z. */
	static final int CROSS_WEST_X = -12;

	/** 참배로: x -4 ~ 4, z GRAND_SOUTH_Z ~ BODY_MAX_Z. 담장은 x ±5, z FENCE_START_Z부터. */
	static final int PATH_HALF_X = 4;
	static final int FENCE_X = -5;
	static final int FENCE_START_Z = GRAND_SOUTH_Z + 1;
	/** 담장 통로 (z 시작, 끝). 폭 3. */
	static final int[][] FENCE_GAPS = {{13, 15}, {20, 22}};
	/** 참배로 석등 (담장 안쪽 x -4)의 z. */
	static final int[] PATH_LANTERN_Z = {12, 18, 24};
	/** 큰 도리이 (참배로 입구), 작은 도리이 (큰 계단 아래). 기둥은 담장 줄 x ±5. */
	static final int BIG_TORII_Z = 26;
	static final int BIG_TORII_PILLAR_HEIGHT = 14;
	static final int SMALL_TORII_Z = FENCE_START_Z;
	static final int SMALL_TORII_PILLAR_HEIGHT = 10;
	/** 도리이 갓돌(가사기)이 기둥 바깥으로 내미는 칸 수. 윗가로대(시마키)는 한 칸 덜, 누키는 1칸. */
	static final int TORII_OVERHANG = 3;
	static final int TORII_PILLAR_X = -FENCE_X;
	/** 고마이누 (서쪽, 큰 계단 아래 옆): x -10, z 9 ~ 10. */
	static final int KOMAINU_X = -10;
	static final int KOMAINU_Z = 9;

	/** 블루 부활 구역 x -41 ~ -23, z 28 ~ 46 (레드는 거울). 19×19 단상이 그대로 들어간다. */
	static final int WING_INNER_X = 23;
	static final int WING_OUTER_X = 41;
	static final int WING_NORTH_Z = 28;
	static final int WING_SOUTH_Z = 46;
	/** 블루 부활 포인트 (-32, 37), 레드 (32, 37). 둘 다 북쪽을 바라본다. */
	static final int SPAWN_X = 32;
	static final int SPAWN_Z = 37;

	/** 맵을 지은 플레이어가 옮겨지는 곳: 신당 앞 큰 계단 위 (0, -4). */
	static final int ARRIVAL_X = 0;
	static final int ARRIVAL_Z = -4;

	/** 점령지 중심 (x, z, 높이, 종류). 설치 순서대로 이름이 A, B, C, D, E. */
	record ZoneSpot(int x, int z, int height, ZoneType type) {
	}

	static final ZoneSpot[] ZONES = {
			new ZoneSpot(-32, 17, 0, ZoneType.NORMAL),                        // A: 서쪽 1층 자갈 마당
			new ZoneSpot(-32, -14, UPPER_HEIGHT, ZoneType.NORMAL),            // B: 서쪽 2층 옆뜰
			new ZoneSpot(0, -15, HALL_FLOOR_HEIGHT, ZoneType.SMALL),          // C: 3층 신당 마루
			new ZoneSpot(32, -14, UPPER_HEIGHT, ZoneType.NORMAL),             // D: 동쪽 2층 옆뜰
			new ZoneSpot(32, 17, 0, ZoneType.NORMAL)};                        // E: 동쪽 1층 자갈 마당

	// ===================== 장식 위치 (서쪽, 동쪽은 거울) =====================

	/** 1층 마당 석등 (x, z). */
	static final int[][] YARD_LANTERNS = {{-53, 0}, {-53, 13}, {-53, 25}, {-44, 25}, {-20, 25}, {-12, -1}};
	/** 1층 마당 화분 (x, z). 꽃은 차례로 {@link #POTTED}. */
	static final int[][] YARD_POTS = {{-53, 6}, {-53, 19}, {-38, 26}, {-26, 26}, {-20, 1}};
	/** 1층 마당 대나무 울타리 (x1, z1, x2, z2). */
	static final int[][] YARD_BAMBOO = {{-54, 8, -54, 10}, {-54, 21, -54, 23}, {-50, 26, -48, 26}};
	/** 1층 마당 나무 (x, z, 0 = 벚나무 / 1 = 단풍나무). */
	static final int[][] YARD_TREES = {{-52, 3, 0}, {-14, 26, 1}};
	/** 데미즈야 서쪽 아래 모서리 (x, z). 4×3. 참배로 바깥, 마당 가장자리. */
	static final int TEMIZUYA_X = -11;
	static final int TEMIZUYA_Z = 23;

	/** 2층 신목 (2×2 줄기의 서북쪽 칸, 바깥 북서 구석). */
	static final int SACRED_TREE_X = -52;
	static final int SACRED_TREE_Z = -23;
	static final int SACRED_TREE_TRUNK = 11;
	/** 2층 에마 걸이 (x, z1, z2): 바깥 남서 구석. */
	static final int[] EMA_RACK = {-53, -8, -5};
	/** 2층 오미쿠지 걸이 (x, z1, z2): 바깥 서쪽 가장자리. */
	static final int[] OMIKUJI = {-54, -14, -11};
	/** 2층 봉납 술통 더미 (x1, x2, z): 옆 계단 남쪽. */
	static final int[] SAKE_BARRELS = {-17, -14, -10};
	/** 2층 가장자리 나무 (x, z, 0 = 벚나무 / 1 = 단풍나무). */
	static final int[][] UPPER_TREES = {{-44, -24, 0}, {-20, -24, 1}};

	// ===================== 블록 =====================

	private static BlockState s(Block block) {
		return block.defaultBlockState();
	}

	/** 바닥 밑돌 (모래, 자갈 아래 받침 포함). */
	static final BlockState BASE = s(Blocks.STONE);
	/** 2층, 3층 단 옹벽과 속 (이끼 낀 낡은 돌). */
	static final BlockState[] WALL_STONE = {s(Blocks.STONE_BRICKS), s(Blocks.STONE_BRICKS), s(Blocks.STONE_BRICKS),
			s(Blocks.MOSSY_STONE_BRICKS), s(Blocks.MOSSY_STONE_BRICKS), s(Blocks.CRACKED_STONE_BRICKS),
			s(Blocks.COBBLESTONE), s(Blocks.MOSSY_COBBLESTONE)};
	/** 3층 단 윗면. */
	static final BlockState[] TERRACE_TOP = {s(Blocks.POLISHED_ANDESITE), s(Blocks.POLISHED_ANDESITE),
			s(Blocks.STONE_BRICKS), s(Blocks.STONE_BRICKS), s(Blocks.MOSSY_STONE_BRICKS)};
	/** 2층 옆뜰 바닥: 돌판, 자갈, 군데군데 이끼. */
	static final BlockState[] UPPER_TOP = {s(Blocks.POLISHED_ANDESITE), s(Blocks.POLISHED_ANDESITE),
			s(Blocks.POLISHED_ANDESITE), s(Blocks.STONE_BRICKS), s(Blocks.STONE_BRICKS), s(Blocks.GRAVEL),
			s(Blocks.GRAVEL), s(Blocks.COBBLESTONE), s(Blocks.MOSS_BLOCK), s(Blocks.MOSSY_STONE_BRICKS)};
	/** 계단 속과 평평한 단. */
	static final BlockState[] STAIR_FILL = {s(Blocks.STONE_BRICKS), s(Blocks.STONE_BRICKS), s(Blocks.STONE_BRICKS),
			s(Blocks.MOSSY_STONE_BRICKS), s(Blocks.MOSSY_STONE_BRICKS), s(Blocks.CRACKED_STONE_BRICKS),
			s(Blocks.MOSSY_COBBLESTONE)};
	/** 계단 디딤 (반 칸). 방향은 짓을 때 정한다. */
	static final BlockState[] STAIR_STEPS = {s(Blocks.STONE_BRICK_STAIRS), s(Blocks.STONE_BRICK_STAIRS),
			s(Blocks.STONE_BRICK_STAIRS), s(Blocks.MOSSY_STONE_BRICK_STAIRS), s(Blocks.MOSSY_STONE_BRICK_STAIRS),
			s(Blocks.COBBLESTONE_STAIRS), s(Blocks.MOSSY_COBBLESTONE_STAIRS)};
	/** 참배로 돌길. */
	static final BlockState[] PATH = {s(Blocks.STONE_BRICKS), s(Blocks.STONE_BRICKS), s(Blocks.STONE_BRICKS),
			s(Blocks.POLISHED_ANDESITE), s(Blocks.POLISHED_ANDESITE), s(Blocks.MOSSY_STONE_BRICKS),
			s(Blocks.CRACKED_STONE_BRICKS)};
	/** 자갈 마당 (밝은 자갈과 모래). 떨어지는 블록이라 아래에 {@link #BASE}를 받친다. */
	static final BlockState[] YARD = {s(Blocks.GRAVEL), s(Blocks.GRAVEL), s(Blocks.GRAVEL), s(Blocks.SAND)};
	/** 마당 경계석. */
	static final BlockState[] CURB = {s(Blocks.POLISHED_ANDESITE), s(Blocks.POLISHED_ANDESITE), s(Blocks.ANDESITE)};
	/** 참배로 담장: 아래 돌, 흰 벽, 위 기와. */
	static final BlockState[] FENCE_BASE = {s(Blocks.STONE_BRICKS), s(Blocks.STONE_BRICKS), s(Blocks.MOSSY_STONE_BRICKS)};
	static final BlockState FENCE_WALL = s(Blocks.CALCITE);
	static final BlockState FENCE_TILE = s(Blocks.DEEPSLATE_TILE_SLAB);

	/** 신당. */
	static final BlockState HALL_FLOOR = s(Blocks.SPRUCE_PLANKS);
	static final BlockState HALL_EDGE = s(Blocks.SPRUCE_SLAB).setValue(SlabBlock.TYPE, SlabType.BOTTOM);
	static final BlockState HALL_PILLAR = MapDecor.log(Blocks.STRIPPED_MANGROVE_LOG, Direction.Axis.Y);
	static final Block HALL_BEAM = Blocks.DARK_OAK_LOG;
	static final BlockState GABLE = s(Blocks.DARK_OAK_PLANKS);
	static final BlockState ROOF_TILE = s(Blocks.DEEPSLATE_TILES);
	static final BlockState ROOF_STAIRS = s(Blocks.DEEPSLATE_TILE_STAIRS);
	static final BlockState ROOF_UNDER = s(Blocks.DARK_OAK_PLANKS);
	static final BlockState ROOF_RIDGE = s(Blocks.POLISHED_BLACKSTONE_BRICKS);
	static final BlockState SAISEN_BODY = s(Blocks.DARK_OAK_PLANKS);
	static final BlockState SAISEN_TOP = s(Blocks.SPRUCE_TRAPDOOR).setValue(TrapDoorBlock.HALF, Half.TOP)
			.setValue(TrapDoorBlock.FACING, Direction.SOUTH);

	/** 나무. */
	static final BlockState CHERRY_LOG = s(Blocks.CHERRY_LOG);
	static final BlockState[] CHERRY_LEAVES = {MapDecor.leaves(Blocks.CHERRY_LEAVES)};
	static final BlockState MAPLE_LOG = s(Blocks.DARK_OAK_LOG);
	static final BlockState[] MAPLE_LEAVES = {MapDecor.leaves(Blocks.RED_POPLAR_LEAVES),
			MapDecor.leaves(Blocks.RED_POPLAR_LEAVES), MapDecor.leaves(Blocks.ORANGE_POPLAR_LEAVES)};
	static final BlockState SACRED_LOG = s(Blocks.DARK_OAK_LOG);
	static final BlockState[] SACRED_LEAVES = {MapDecor.leaves(Blocks.OAK_LEAVES), MapDecor.leaves(Blocks.DARK_OAK_LEAVES)};
	/** 경계 담장: 아래 돌은 {@link #WALL_STONE}, 위 흰 흙벽, 맨 위 검은 기와. */
	static final BlockState BOUNDARY_PLASTER = s(Blocks.CALCITE);
	static final BlockState BOUNDARY_TILE = s(Blocks.DEEPSLATE_TILES);
	/** 마당 화분 꽃 (차례로). */
	static final Block[] POTTED = {Blocks.POTTED_RED_TULIP, Blocks.POTTED_FERN, Blocks.POTTED_WHITE_TULIP,
			Blocks.POTTED_AZALEA, Blocks.POTTED_CHERRY_SAPLING};
	static final BlockState BAMBOO_FENCE = s(Blocks.BAMBOO_FENCE);

	private MapTwo() {
	}

	// ===================== 모양 판정 (맵 좌표, 동서 대칭이라 |x|로 본다) =====================

	/** 1층 바닥이 있는 칸 (본체 + 부활 구역 자리). */
	static boolean isFloor(int x, int z) {
		return distanceToFloor(x, z) == 0;
	}

	/** 바닥까지 체비쇼프 거리 (바닥이면 0). 경계 담장과 배리어 자리를 정한다. */
	static int distanceToFloor(int x, int z) {
		int ax = Math.abs(x);
		int body = rectDistance(ax, z, 0, BODY_HALF_X, BODY_MIN_Z, BODY_MAX_Z);
		int wing = rectDistance(ax, z, WING_INNER_X, WING_OUTER_X, WING_NORTH_Z, WING_SOUTH_Z);
		return Math.min(body, wing);
	}

	private static int rectDistance(int x, int z, int minX, int maxX, int minZ, int maxZ) {
		int dx = Math.max(0, Math.max(minX - x, x - maxX));
		int dz = Math.max(0, Math.max(minZ - z, z - maxZ));
		return Math.max(dx, dz);
	}

	static boolean inLowStair(int x, int z) {
		int ax = Math.abs(x);
		return ax >= -LOW_STAIR_EAST_X && ax <= -LOW_STAIR_WEST_X && z > UPPER_SOUTH_Z && z < LOW_STAIR_SOUTH_Z;
	}

	static boolean inSideStair(int x, int z) {
		int ax = Math.abs(x);
		return ax >= TERRACE_HALF_X && ax <= -SIDE_STAIR_WEST_X && z >= SIDE_STAIR_NORTH_Z && z <= SIDE_STAIR_SOUTH_Z;
	}

	static boolean inGrandStair(int x, int z) {
		return Math.abs(x) <= GRAND_HALF_X && z > TERRACE_SOUTH_Z && z <= GRAND_SOUTH_Z;
	}

	static boolean inCrossStair(int x, int z) {
		int ax = Math.abs(x);
		return ax > GRAND_HALF_X && ax <= -CROSS_WEST_X && z > TERRACE_SOUTH_Z && z <= UPPER_SOUTH_Z;
	}

	/** 참배로 가운데 (장식 금지): x -3 ~ 3. 석등은 가장자리 x ±4에만. */
	static boolean inPathCenter(int x, int z) {
		return Math.abs(x) < PATH_HALF_X && z >= GRAND_SOUTH_Z;
	}

	/** 1층 자갈 마당 칸 (참배로, 계단, 담장 바깥). */
	static boolean isYard(int x, int z) {
		int ax = Math.abs(x);
		if (ax > BODY_HALF_X || z <= UPPER_SOUTH_Z || z > BODY_MAX_Z || inLowStair(x, z)) {
			return false;
		}
		return z <= GRAND_SOUTH_Z ? ax > GRAND_HALF_X : ax > -FENCE_X;
	}

	/** 장식을 놓아도 되는 칸: 점령지 원(반지름 + 1) 밖, 계단 밖, 참배로 가운데 밖. */
	static boolean decorOk(int x, int z) {
		for (ZoneSpot zone : ZONES) {
			int r = zone.type().radius() + 1;
			if (sq(x - zone.x()) + sq(z - zone.z()) <= sq(r)) {
				return false;
			}
		}
		return !inLowStair(x, z) && !inSideStair(x, z) && !inGrandStair(x, z) && !inCrossStair(x, z)
				&& !inPathCenter(x, z);
	}

	private static int sq(int v) {
		return v * v;
	}

	/** 장식 자리를 확인한다. 안 되는 자리면 문제로 남기고 false. */
	private static boolean spot(MirrorBuilder m, int x, int z, String what) {
		if (decorOk(x, z)) {
			return true;
		}
		m.problem(what + " (" + x + ", " + z + ") 자리가 점령지/계단/참배로와 겹쳐 빼고 지음");
		return false;
	}

	// ===================== 짓기 =====================

	/**
	 * 짓는다. 기존 점령지, 부활 포인트, 전에 지은 맵은 {@link GameMaps}가 먼저 지운다.
	 *
	 * @param y0 1층 바닥 블록 높이
	 */
	static void build(MapBuilder builder, int y0) {
		ServerLevel level = builder.level();
		MirrorBuilder m = new MirrorBuilder(builder, y0);

		ground(m);
		terraces(m);
		stairs(m);
		approach(m);
		yards(m);
		hall(m);
		upperGardens(m);
		boundary(m, level.getMaxY() - y0); // 마지막: 담장 자리로 넘어간 나뭇잎 등을 덮고 배리어를 친다

		// 부활 구역 (높이 6 단상): 1층 바닥 블록 기준
		builder.spawn(ZoneTeam.BLUE, SpawnPoint.balcony(level.dimension(),
				builder.pos(-SPAWN_X, y0, SPAWN_Z), Direction.NORTH.toYRot()));
		builder.spawn(ZoneTeam.RED, SpawnPoint.balcony(level.dimension(),
				builder.pos(SPAWN_X, y0, SPAWN_Z), Direction.NORTH.toYRot()));

		// 맵을 지은 플레이어: 신당 앞 큰 계단 위 (발 높이 = 그 줄 계단 윗면)
		builder.arrival(ARRIVAL_X, y0 + grandHalfSteps(ARRIVAL_Z) / 2 + 1, ARRIVAL_Z);

		for (ZoneSpot spot : ZONES) {
			builder.zone(builder.pos(spot.x(), y0 + spot.height(), spot.z()), spot.type());
		}
	}

	/** 바닥과 안쪽 비우기. 겉 바닥은 구역별로 뒤에서 다시 깐다. */
	private static void ground(MirrorBuilder m) {
		for (int x = -BODY_HALF_X; x <= 0; x++) {
			for (int z = BODY_MIN_Z; z <= WING_SOUTH_Z; z++) {
				if (isFloor(x, z)) {
					m.set(x, 0, z, BASE);
					m.column(x, z, 1, CLEAR_HEIGHT, MapBuilder.AIR);
				}
			}
		}
	}

	/** 2층 옆뜰 (높이 4)과 3층 단 (높이 8). 옆면은 모두 수직 돌벽. */
	private static void terraces(MirrorBuilder m) {
		for (int x = -BODY_HALF_X; x <= 0; x++) {
			for (int z = BODY_MIN_Z; z <= UPPER_SOUTH_Z; z++) {
				boolean terrace = x >= -TERRACE_HALF_X && z <= TERRACE_SOUTH_Z;
				int top = terrace ? TERRACE_HEIGHT : UPPER_HEIGHT;
				m.column(x, z, 1, top - 1, WALL_STONE);
				m.set(x, top, z, pick(terrace ? TERRACE_TOP : UPPER_TOP, x, top, z));
			}
		}
	}

	/** 큰 계단 z 줄의 높이 (반 칸 단위): z -5 → 15 (7.5칸) ... z 9 → 1, z 10 → 0. */
	private static int grandHalfSteps(int z) {
		return 2 * TERRACE_HEIGHT - (z - TERRACE_SOUTH_Z);
	}

	private static void stairs(MirrorBuilder m) {
		// 중앙 큰 계단: 3층 단 앞(높이 8)에서 남쪽으로 한 줄에 반 칸씩 1층까지.
		for (int x = -GRAND_HALF_X; x <= 0; x++) {
			for (int z = TERRACE_SOUTH_Z + 1; z < GRAND_SOUTH_Z; z++) {
				halfStepColumn(m, x, z, grandHalfSteps(z), Direction.NORTH);
			}
		}
		// 2층 → 큰 계단 옆 계단: 큰 계단 옆줄 높이에서 서쪽으로 반 칸씩 낮아져 2층과 이어진다.
		for (int x = CROSS_WEST_X; x < -GRAND_HALF_X; x++) {
			for (int z = TERRACE_SOUTH_Z + 1; z <= UPPER_SOUTH_Z; z++) {
				int half = grandHalfSteps(z) - (-GRAND_HALF_X - x);
				halfStepColumn(m, x, z, Math.max(half, 2 * UPPER_HEIGHT), Direction.EAST);
			}
		}
		// 1→2 계단: z 7(높이 0)에서 북쪽으로 올라 z -3의 2층(높이 4)과 이어진다.
		int lowRun = LOW_STAIR_SOUTH_Z - UPPER_SOUTH_Z; // 10
		for (int x = LOW_STAIR_WEST_X; x <= LOW_STAIR_EAST_X; x++) {
			for (int z = UPPER_SOUTH_Z + 1; z < LOW_STAIR_SOUTH_Z; z++) {
				int i = LOW_STAIR_SOUTH_Z - z;
				halfStepColumn(m, x, z, i * 2 * UPPER_HEIGHT / lowRun, Direction.NORTH);
			}
		}
		// 2→3 옆 계단: 서쪽 끝 2층 높이에서 동쪽으로 한 줄에 한 칸씩 (각 칸이 계단 블록이라 반 칸씩 걷는다).
		for (int x = SIDE_STAIR_WEST_X + 2; x < -TERRACE_HALF_X; x++) {
			int half = 2 * UPPER_HEIGHT + 2 * (x - (SIDE_STAIR_WEST_X + 1)) - 1;
			for (int z = SIDE_STAIR_NORTH_Z; z <= SIDE_STAIR_SOUTH_Z; z++) {
				halfStepColumn(m, x, z, half, Direction.EAST);
			}
		}
	}

	/**
	 * 계단 한 칸: 높이 half/2까지 꽉 채우고, 반 칸이 남으면 그 위에 계단 블록(오르는 방향 up)을 놓는다.
	 * half는 반 칸 단위 높이 (0이면 아무것도 안 함).
	 */
	private static void halfStepColumn(MirrorBuilder m, int x, int z, int half, Direction up) {
		int full = half / 2;
		m.column(x, z, 1, full, STAIR_FILL);
		if (half % 2 == 1) {
			m.set(x, full + 1, z, MapDecor.stairs(pick(STAIR_STEPS, x, full + 1, z), up));
		}
	}

	/** 참배로: 돌길, 담장, 도리이, 석등, 고마이누. */
	private static void approach(MirrorBuilder m) {
		for (int x = FENCE_X; x <= 0; x++) {
			for (int z = GRAND_SOUTH_Z; z <= BODY_MAX_Z; z++) {
				m.set(x, 0, z, pick(PATH, x, 0, z));
			}
		}
		for (int x = -GRAND_HALF_X; x < FENCE_X; x++) {
			m.set(x, 0, GRAND_SOUTH_Z, pick(PATH, x, 0, GRAND_SOUTH_Z)); // 큰 계단 발치
		}
		// 담장 (높이 2: 돌, 흰 벽) + 기와. 통로와 도리이 기둥 자리는 비운다.
		for (int z = FENCE_START_Z; z <= BODY_MAX_Z; z++) {
			if (inFenceGap(z) || z == SMALL_TORII_Z || z == BIG_TORII_Z) {
				continue;
			}
			m.set(FENCE_X, 1, z, pick(FENCE_BASE, FENCE_X, 1, z));
			m.set(FENCE_X, 2, z, FENCE_WALL);
			m.set(FENCE_X, 3, z, FENCE_TILE);
		}
		MapDecor.torii(m, BIG_TORII_Z, TORII_PILLAR_X, BIG_TORII_PILLAR_HEIGHT, TORII_OVERHANG, 0);
		MapDecor.torii(m, SMALL_TORII_Z, TORII_PILLAR_X, SMALL_TORII_PILLAR_HEIGHT, TORII_OVERHANG, 0);
		for (int z : PATH_LANTERN_Z) {
			if (spot(m, -PATH_HALF_X, z, "참배로 석등")) {
				MapDecor.stoneLantern(m, -PATH_HALF_X, 0, z);
			}
		}
		if (spot(m, KOMAINU_X, KOMAINU_Z, "고마이누") && spot(m, KOMAINU_X, KOMAINU_Z + 1, "고마이누")) {
			MapDecor.komainu(m, KOMAINU_X, KOMAINU_Z, 0, Direction.EAST);
		}
	}

	private static boolean inFenceGap(int z) {
		for (int[] gap : FENCE_GAPS) {
			if (z >= gap[0] && z <= gap[1]) {
				return true;
			}
		}
		return false;
	}

	/** 1층 자갈 마당 (A, E): 자갈과 모래, 가장자리 경계석, 바깥 가장자리 장식, 데미즈야. */
	private static void yards(MirrorBuilder m) {
		for (int x = -BODY_HALF_X; x <= 0; x++) {
			for (int z = UPPER_SOUTH_Z + 1; z <= BODY_MAX_Z; z++) {
				if (!isYard(x, z)) {
					continue;
				}
				if (isYardEdge(x, z)) {
					m.set(x, 0, z, pick(CURB, x, 0, z));
				} else {
					BlockState gravel = pick(YARD, x, 0, z);
					m.set(x, 0, z, gravel);
					if (gravel.getBlock() instanceof FallingBlock) {
						m.set(x, -1, z, BASE);
					}
				}
			}
		}
		for (int[] p : YARD_LANTERNS) {
			if (spot(m, p[0], p[1], "마당 석등")) {
				MapDecor.stoneLantern(m, p[0], 0, p[1]);
			}
		}
		for (int i = 0; i < YARD_POTS.length; i++) {
			int[] p = YARD_POTS[i];
			if (spot(m, p[0], p[1], "화분")) {
				MapDecor.pot(m, p[0], 0, p[1], POTTED[i % POTTED.length]);
			}
		}
		for (int[] r : YARD_BAMBOO) {
			if (spot(m, r[0], r[1], "대나무 울타리") && spot(m, r[2], r[3], "대나무 울타리")) {
				MapDecor.fenceRun(m, r[0], r[1], r[2], r[3], 1, BAMBOO_FENCE);
			}
		}
		for (int[] t : YARD_TREES) {
			if (spot(m, t[0], t[1], "마당 나무")) {
				tree(m, t[0], 0, t[1], t[2]);
			}
		}
		if (spot(m, TEMIZUYA_X, TEMIZUYA_Z, "데미즈야") && spot(m, TEMIZUYA_X + 3, TEMIZUYA_Z + 2, "데미즈야")) {
			MapDecor.temizuya(m, TEMIZUYA_X, TEMIZUYA_Z, 0);
		}
	}

	/** 마당 가장자리 (옆 8칸 중 마당이 아닌 칸이 있음): 경계석 자리. */
	private static boolean isYardEdge(int x, int z) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (!isYard(x + dx, z + dz)) {
					return true;
				}
			}
		}
		return false;
	}

	private static void tree(MirrorBuilder m, int x, int h, int z, int kind) {
		if (kind == 0) {
			MapDecor.tree(m, x, h, z, CHERRY_LOG, CHERRY_LEAVES, 4);
		} else {
			MapDecor.tree(m, x, h, z, MAPLE_LOG, MAPLE_LEAVES, 4);
		}
	}

	/** 3층 신당: 나무 마루, 빨간 기둥, 들보, 휘어진 큰 지붕, 시메나와와 방울, 새전함. 벽은 없다. */
	private static void hall(MirrorBuilder m) {
		// 마루 (단 위 1칸). 가장자리 한 줄은 반 블록이라 어디서든 걸어 오른다.
		for (int x = -HALL_HALF_X; x <= 0; x++) {
			for (int z = HALL_NORTH_Z; z <= HALL_SOUTH_Z; z++) {
				boolean edge = x == -HALL_HALF_X || z == HALL_NORTH_Z || z == HALL_SOUTH_Z;
				m.set(x, HALL_FLOOR_HEIGHT, z, edge ? HALL_EDGE : HALL_FLOOR);
			}
		}
		// 들보: 마루 가장자리 위를 한 바퀴.
		BlockState beamX = MapDecor.log(HALL_BEAM, Direction.Axis.X);
		BlockState beamZ = MapDecor.log(HALL_BEAM, Direction.Axis.Z);
		for (int x = -HALL_HALF_X; x <= 0; x++) {
			m.set(x, HALL_BEAM_HEIGHT, HALL_NORTH_Z, beamX);
			m.set(x, HALL_BEAM_HEIGHT, HALL_SOUTH_Z, beamX);
		}
		for (int z = HALL_NORTH_Z; z <= HALL_SOUTH_Z; z++) {
			m.set(-HALL_HALF_X, HALL_BEAM_HEIGHT, z, beamZ);
		}
		// 기둥 (마루부터 들보까지)
		for (int[] p : HALL_PILLARS) {
			if (sq(p[0] - ZONES[2].x()) + sq(p[1] - ZONES[2].z()) <= sq(ZONES[2].type().radius())) {
				m.problem("신당 기둥 (" + p[0] + ", " + p[1] + ")이 C 원 안이라 빼고 지음");
				continue;
			}
			m.column(p[0], p[1], HALL_FLOOR_HEIGHT, HALL_BEAM_HEIGHT, HALL_PILLAR);
		}
		// 지붕: 동서 방향 용마루, 남북으로 휘어 내려오는 기와. 처마 끝 모서리는 위로 들린다.
		int ridgeRow = ROOF_PROFILE.length - 1;
		int ridgeTop = ROOF_BASE_HEIGHT + ROOF_PROFILE[ridgeRow];
		for (int x = -ROOF_HALF_X; x <= 0; x++) {
			for (int z = ROOF_NORTH_Z; z <= ROOF_SOUTH_Z; z++) {
				int d = Math.min(Math.min(z - ROOF_NORTH_Z, ROOF_SOUTH_Z - z), ridgeRow);
				int y = ROOF_BASE_HEIGHT + ROOF_PROFILE[d];
				BlockState tile;
				if (d == ridgeRow) {
					tile = ROOF_RIDGE;
				} else if (ROOF_PROFILE[d + 1] > ROOF_PROFILE[d]) {
					boolean northSlope = z - ROOF_NORTH_Z < ROOF_SOUTH_Z - z;
					tile = MapDecor.stairs(ROOF_STAIRS, northSlope ? Direction.SOUTH : Direction.NORTH);
				} else {
					tile = ROOF_TILE;
				}
				m.set(x, y, z, tile);
				if (ROOF_PROFILE[d] > 0) {
					m.set(x, y - 1, z, ROOF_UNDER); // 안에서 올려다보는 어두운 나무 천장
				}
				int edge = x + ROOF_HALF_X; // 0 = 동서 끝 줄
				int lift = d == 0 ? Math.max(0, 2 - edge) : d == 1 ? Math.max(0, 1 - edge) : 0;
				m.column(x, z, y + 1, y + lift, ROOF_TILE);
				// 박공: 동서 들보 위를 지붕 밑까지 막는다.
				if (x == -HALL_HALF_X && z >= HALL_NORTH_Z && z <= HALL_SOUTH_Z) {
					m.column(x, z, HALL_BEAM_HEIGHT + 1, y - 1, GABLE);
				}
			}
		}
		for (int x = -ROOF_HALF_X; x <= 0; x++) {
			for (int z = ROOF_NORTH_Z + ridgeRow; z <= ROOF_SOUTH_Z - ridgeRow; z++) {
				m.set(x, ridgeTop + 1, z, x == -ROOF_HALF_X ? ROOF_RIDGE : beamX); // 용마루 장식, 끝은 검은 돌
			}
		}
		// 앞쪽 들보 아래 시메나와와 방울, 그 아래 새전함 (C 원 바깥 마루 앞쪽 끝)
		for (int x = -SHIMENAWA_HALF_X; x <= 0; x++) {
			m.set(x, HALL_BEAM_HEIGHT - 1, HALL_SOUTH_Z, MapDecor.ROPE);
			if (x != 0 && x % 2 == 0) {
				m.set(x, HALL_BEAM_HEIGHT - 2, HALL_SOUTH_Z, MapDecor.ROPE_TASSEL);
			}
		}
		m.set(0, HALL_BEAM_HEIGHT - 2, HALL_SOUTH_Z, MapDecor.bell(Direction.SOUTH));
		for (int x = -SAISEN_HALF_X; x <= 0; x++) {
			m.set(x, HALL_FLOOR_HEIGHT + 1, SAISEN_Z, SAISEN_BODY);
			m.set(x, HALL_FLOOR_HEIGHT + 2, SAISEN_Z, SAISEN_TOP);
		}
	}

	/** 2층 옆뜰 (B, D) 장식: 신목, 에마 걸이, 오미쿠지, 술통 더미, 가장자리 나무. */
	private static void upperGardens(MirrorBuilder m) {
		int h = UPPER_HEIGHT;
		if (spot(m, SACRED_TREE_X - 1, SACRED_TREE_Z - 1, "신목") && spot(m, SACRED_TREE_X + 2, SACRED_TREE_Z + 2, "신목")) {
			MapDecor.sacredTree(m, SACRED_TREE_X, h, SACRED_TREE_Z, SACRED_LOG, SACRED_LEAVES, SACRED_TREE_TRUNK);
		}
		if (spot(m, EMA_RACK[0], EMA_RACK[1], "에마 걸이") && spot(m, EMA_RACK[0], EMA_RACK[2], "에마 걸이")) {
			MapDecor.emaRack(m, EMA_RACK[0], EMA_RACK[1], EMA_RACK[2], h, Direction.EAST);
		}
		if (spot(m, OMIKUJI[0], OMIKUJI[1], "오미쿠지") && spot(m, OMIKUJI[0], OMIKUJI[2], "오미쿠지")) {
			MapDecor.omikuji(m, OMIKUJI[0], OMIKUJI[1], OMIKUJI[2], h);
		}
		if (spot(m, SAKE_BARRELS[0], SAKE_BARRELS[2], "술통") && spot(m, SAKE_BARRELS[1], SAKE_BARRELS[2], "술통")) {
			MapDecor.sakeBarrels(m, SAKE_BARRELS[0], SAKE_BARRELS[1], SAKE_BARRELS[2], h, Direction.SOUTH);
		}
		for (int[] t : UPPER_TREES) {
			if (spot(m, t[0], t[1], "옆뜰 나무")) {
				tree(m, t[0], h, t[1], t[2]);
			}
		}
	}

	/**
	 * 경계 담장: 바닥을 둘러싼 한 줄에 높이 {@link #BOUNDARY_HEIGHT} 담장 (아래 돌, 위 흰 흙벽, 맨 위 검은 기와).
	 * 담장 위와 담장 바깥 한 줄은 건축 높이 끝까지 배리어. 바깥 배리어 줄은 바닥 높이부터 꽉 채우므로
	 * 담장 너머로 삐져나간 나뭇잎(신목 등)도 덮는다.
	 */
	private static void boundary(MirrorBuilder m, int topHeight) {
		for (int x = -BODY_HALF_X - 2; x <= 0; x++) {
			for (int z = BODY_MIN_Z - 2; z <= WING_SOUTH_Z + 2; z++) {
				int d = distanceToFloor(x, z);
				if (d == 2) {
					m.column(x, z, 0, topHeight, MapBuilder.BARRIER);
				} else if (d == 1) {
					m.set(x, 0, z, BASE);
					m.column(x, z, 1, BOUNDARY_STONE_TOP, WALL_STONE);
					m.column(x, z, BOUNDARY_STONE_TOP + 1, BOUNDARY_HEIGHT - 1, BOUNDARY_PLASTER);
					m.set(x, BOUNDARY_HEIGHT, z, BOUNDARY_TILE);
					m.column(x, z, BOUNDARY_HEIGHT + 1, topHeight, MapBuilder.BARRIER);
				}
			}
		}
	}
}

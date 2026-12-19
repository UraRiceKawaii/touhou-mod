package com.touhoumod.map;

import com.touhoumod.respawn.SpawnPoint;
import com.touhoumod.team.ZoneTeam;
import com.touhoumod.zone.ZoneType;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * 3번 맵 "지옥 나선". 두 갈래 나선이 맞물린 원형 맵, 중심 기준 180도 회전 대칭.
 * 모양(구역, 바닥 높이, 벽)은 {@link MapThreeLayout}이 계산하고, 여기서는 블록과 장식만 정한다.
 * (명령어 /touhou map build 3은 맵 좌표 = 절대 x, z, C 광장 바닥 = 내 발밑 블록 높이. 아이템은 클릭한 블록이 (0, 0).)
 *
 * <ul>
 *   <li>나선 바닥: 블랙스톤, 현무암, 네더랙 (반 칸은 반 블록). C 광장: 매끄러운 현무암과 블랙스톤 벽돌 동심원.</li>
 *   <li>벽: 블랙스톤과 네더 벽돌. 나선 사이 벽 꼭대기에 영혼 등불, 영혼 횃불을 띄엄띄엄.</li>
 *   <li>바깥 바위 면: 위쪽에 늘어진 쇠사슬, 군데군데 유리 너머 용암 틈 (용암은 사방이 막혀 흐르지 않고 닿을 수 없음).</li>
 *   <li>광장 가장자리: 마그마 블록과 영혼 불꽃 조각을 띄엄띄엄 둘러 낮은 원형 테두리 (사이로 드나듦).</li>
 *   <li>벽 옆에 진홍빛, 뒤틀린 균류.</li>
 *   <li>장식은 높이 2 이하 (쇠사슬은 바닥에서 높이 떨어진 바위 면 위쪽). 거점 원 안, 길 가운데, 부활 단상 위에는 없다.</li>
 *   <li>맵 원 둘레 담장은 높이 {@link MapThreeLayout#ROCK_HEIGHT}, 그 위는 건축 높이 끝까지 배리어.</li>
 * </ul>
 */
public final class MapThree {
	/** 맵 안쪽을 비우는 높이 (광장 바닥 위 블록 수). */
	static final int CLEAR_HEIGHT = 35;

	/** 맵을 지은 플레이어가 옮겨지는 곳: C 광장 (C 원 바깥 남쪽). */
	static final int ARRIVAL_X = 0;
	static final int ARRIVAL_Z = 10;

	// ===================== 장식 간격 (위치 해시를 나눈 나머지로 고름: 숫자가 클수록 드묾) =====================

	/** 나선 사이 벽 꼭대기 등불 (이 중 하나는 등불, 하나는 횃불). */
	static final int WALL_LIGHT_EVERY = 10;
	/** 바깥 바위 면 쇠사슬. 바닥에서 CHAIN_MIN_CLEARANCE칸 위부터 바위 꼭대기 아래까지, 최대 CHAIN_LENGTH칸. */
	static final int CHAIN_EVERY = 9;
	static final int CHAIN_LENGTH = 5;
	static final int CHAIN_MIN_CLEARANCE = 6;
	/** 바위 면 용암 틈 (유리 너머 높이 3 용암 기둥). */
	static final int LAVA_EVERY = 17;
	static final int LAVA_HEIGHT = 3;
	/** 벽 옆 균류. */
	static final int FUNGUS_EVERY = 11;
	/** 광장 가장자리 테두리: 반지름, 한 바퀴 조각 수, 조각 각도 (나머지는 드나드는 틈). */
	static final int RIM_RADIUS = 15;
	static final int RIM_SEGMENTS = 12;
	static final double RIM_SEGMENT_DEGREES = 11;

	// ===================== 블록 =====================

	private static BlockState s(Block block) {
		return block.defaultBlockState();
	}

	private static BlockState slab(Block block) {
		return s(block).setValue(SlabBlock.TYPE, SlabType.BOTTOM);
	}

	/** 나선 바닥 윗면, 속. */
	static final BlockState[] ARM_TOP = {s(Blocks.BLACKSTONE), s(Blocks.BLACKSTONE), s(Blocks.BLACKSTONE),
			s(Blocks.BASALT), s(Blocks.BASALT), s(Blocks.NETHERRACK), s(Blocks.NETHERRACK)};
	static final BlockState[] ARM_FILL = {s(Blocks.BLACKSTONE), s(Blocks.NETHERRACK)};
	/** 반 칸 높이 (경사로). */
	static final BlockState[] ARM_SLAB = {slab(Blocks.BLACKSTONE_SLAB), slab(Blocks.BLACKSTONE_SLAB),
			slab(Blocks.POLISHED_BLACKSTONE_SLAB), slab(Blocks.NETHER_BRICK_SLAB)};
	/** 광장 동심원 (2칸 폭 고리를 번갈아). */
	static final BlockState PLAZA_A = s(Blocks.SMOOTH_BASALT);
	static final BlockState PLAZA_B = s(Blocks.POLISHED_BLACKSTONE_BRICKS);
	/** 벽, 바깥 담장. */
	static final BlockState[] WALL = {s(Blocks.BLACKSTONE), s(Blocks.BLACKSTONE), s(Blocks.NETHER_BRICKS),
			s(Blocks.NETHER_BRICKS), s(Blocks.POLISHED_BLACKSTONE_BRICKS), s(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS),
			s(Blocks.CRACKED_NETHER_BRICKS)};
	/** 나선 바깥을 채운 바위. */
	static final BlockState[] ROCK = {s(Blocks.BLACKSTONE), s(Blocks.BLACKSTONE), s(Blocks.BASALT),
			s(Blocks.NETHERRACK), s(Blocks.NETHERRACK), s(Blocks.GILDED_BLACKSTONE)};
	/** 부활 단상 아래 받침 (단상은 SpawnPoints가 짓는다). */
	static final BlockState SPAWN_BASE = s(Blocks.BLACKSTONE);

	static final BlockState SOUL_LANTERN = s(Blocks.SOUL_LANTERN).setValue(LanternBlock.HANGING, false);
	static final BlockState SOUL_TORCH = s(Blocks.SOUL_TORCH);
	static final BlockState CHAIN = s(Blocks.IRON_CHAIN).setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
	static final BlockState LAVA_GLASS = s(Blocks.GLASS);
	static final BlockState LAVA = s(Blocks.LAVA);
	static final BlockState RIM_MAGMA = s(Blocks.MAGMA_BLOCK);
	static final BlockState RIM_SOUL_SOIL = s(Blocks.SOUL_SOIL);
	static final BlockState RIM_FIRE = s(Blocks.SOUL_FIRE);
	static final BlockState[][] FUNGI = {
			{s(Blocks.CRIMSON_NYLIUM), s(Blocks.CRIMSON_FUNGUS)},
			{s(Blocks.WARPED_NYLIUM), s(Blocks.WARPED_FUNGUS)}};

	private MapThree() {
	}

	/** 180도 회전 대칭인 위치 해시 ((x, z)와 (-x, -z)가 같은 값). */
	static int hash(int x, int z, int salt) {
		if (x < 0 || (x == 0 && z < 0)) {
			x = -x;
			z = -z;
		}
		return MirrorBuilder.hash(x, salt, z);
	}

	private static BlockState pick(BlockState[] palette, int x, int y, int z) {
		return palette[hash(x, z, y * 31 + 7) % palette.length];
	}

	// ===================== 짓기 =====================

	/**
	 * 짓는다. 기존 점령지, 부활 포인트, 전에 지은 맵은 {@link GameMaps}가 먼저 지운다.
	 *
	 * @param y0 C 광장 바닥 블록 높이
	 */
	static void build(MapBuilder builder, int y0) {
		ServerLevel level = builder.level();
		MapThreeLayout layout = MapThreeLayout.get();
		int top = level.getMaxY();

		terrain(builder, layout, y0, top);
		decorate(builder, layout, y0);

		// 부활 단상: 블루 입구 바닥 높이 기준 6칸 위 (단상 블록은 SpawnPoints가 짓는다)
		MapThreeLayout.Spawn blue = layout.blueSpawn();
		MapThreeLayout.Spawn red = layout.redSpawn();
		builder.spawn(ZoneTeam.BLUE, SpawnPoint.balconyFacingExactly(level.dimension(),
				builder.pos(blue.centerX(), y0 + blue.base(), blue.centerZ()), blue.yaw()));
		builder.spawn(ZoneTeam.RED, SpawnPoint.balconyFacingExactly(level.dimension(),
				builder.pos(red.centerX(), y0 + red.base(), red.centerZ()), red.yaw()));

		builder.arrival(ARRIVAL_X, y0 + 1, ARRIVAL_Z);

		for (MapThreeLayout.Zone zone : layout.zones()) {
			ZoneType type = zone.radius() == MapThreeLayout.SMALL_ZONE_RADIUS ? ZoneType.SMALL : ZoneType.NORMAL;
			builder.zone(builder.pos(zone.x(), y0 + zone.height(), zone.z()), type);
		}
	}

	/** 바닥, 벽, 바위, 테두리 담장과 배리어, 안쪽 비우기. */
	private static void terrain(MapBuilder b, MapThreeLayout l, int y0, int top) {
		int h = MapThreeLayout.HALF;
		int rockTop = y0 + MapThreeLayout.ROCK_HEIGHT;
		for (int x = -h; x <= h; x++) {
			for (int z = -h; z <= h; z++) {
				MapThreeLayout.Region region = l.regionAt(x, z);
				switch (region) {
					case OUTSIDE -> {
						continue;
					}
					case BOUNDARY -> {
						for (int y = y0; y <= rockTop; y++) {
							b.set(x, y, z, pick(WALL, x, y, z));
						}
						b.column(x, z, rockTop + 1, top, MapBuilder.BARRIER);
						continue;
					}
					case ROCK -> {
						for (int y = y0; y <= rockTop; y++) {
							b.set(x, y, z, pick(ROCK, x, y, z));
						}
						b.column(x, z, rockTop + 1, y0 + CLEAR_HEIGHT, MapBuilder.AIR);
						continue;
					}
					case SPAWN -> {
						b.column(x, z, y0, y0 + l.halfAt(x, z) / 2, SPAWN_BASE);
						b.column(x, z, y0 + l.halfAt(x, z) / 2 + 1, y0 + CLEAR_HEIGHT, MapBuilder.AIR);
						continue;
					}
					case PLAZA -> {
						b.set(x, y0, z, plazaFloor(x, z));
						b.column(x, z, y0 + 1, y0 + CLEAR_HEIGHT, MapBuilder.AIR);
						continue;
					}
					default -> {
					}
				}
				// 나선 (블루, 레드)
				if (l.isWall(x, z)) {
					int wallTop = y0 + l.wallTopAt(x, z);
					for (int y = y0; y <= wallTop; y++) {
						b.set(x, y, z, pick(WALL, x, y, z));
					}
					b.column(x, z, wallTop + 1, y0 + CLEAR_HEIGHT, MapBuilder.AIR);
					continue;
				}
				int half = l.halfAt(x, z);
				int full = half / 2;
				for (int y = y0; y < y0 + full; y++) {
					b.set(x, y, z, pick(ARM_FILL, x, y, z));
				}
				b.set(x, y0 + full, z, pick(ARM_TOP, x, y0 + full, z));
				int airFrom = y0 + full + 1;
				if (half % 2 == 1) {
					b.set(x, airFrom, z, pick(ARM_SLAB, x, airFrom, z));
					airFrom++;
				}
				b.column(x, z, airFrom, y0 + CLEAR_HEIGHT, MapBuilder.AIR);
			}
		}
	}

	/** 광장 바닥: 반지름 16 안은 동심원 무늬, 그 밖(나선 안쪽 끝과 이어지는 틈)은 나선 바닥과 같게. */
	private static BlockState plazaFloor(int x, int z) {
		double r = Math.sqrt((double) x * x + (double) z * z);
		if (r >= MapThreeLayout.PLAZA_RADIUS) {
			return pick(ARM_TOP, x, 0, z);
		}
		return ((int) (r / 2)) % 2 == 0 ? PLAZA_A : PLAZA_B;
	}

	/** 장식: 벽 위 등불, 바위 면 쇠사슬과 용암 틈, 광장 테두리, 균류. */
	private static void decorate(MapBuilder b, MapThreeLayout l, int y0) {
		int h = MapThreeLayout.HALF;
		int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
		for (int x = -h; x <= h; x++) {
			for (int z = -h; z <= h; z++) {
				// 나선 사이 벽 꼭대기 등불
				if (l.isWall(x, z)) {
					int light = hash(x, z, 1) % WALL_LIGHT_EVERY;
					int y = y0 + l.wallTopAt(x, z) + 1;
					if (light == 0) {
						b.set(x, y, z, SOUL_LANTERN);
					} else if (light == WALL_LIGHT_EVERY / 2) {
						b.set(x, y, z, SOUL_TORCH);
					}
					continue;
				}
				if (!l.isWalkable(x, z) || !l.isArm(x, z)) {
					if (l.regionAt(x, z) == MapThreeLayout.Region.PLAZA) {
						rim(b, x, z, y0);
					}
					continue;
				}
				boolean inZone = l.inAnyZone(x, z, 1);
				boolean nearSpawn = l.nearSpawn(x, z, 1);
				int floor = l.floorBlocks(x, z);
				for (int[] d : dirs) {
					int rx = x + d[0];
					int rz = z + d[1];
					MapThreeLayout.Region side = l.regionAt(rx, rz);
					if (side != MapThreeLayout.Region.ROCK && side != MapThreeLayout.Region.BOUNDARY) {
						continue;
					}
					// 바위 면 위쪽에 늘어진 쇠사슬 (이 칸 공중, 바닥에서 높이 떨어진 곳)
					if (!inZone && hash(x, z, 2) % CHAIN_EVERY == 0) {
						int chainTop = MapThreeLayout.ROCK_HEIGHT - 1;
						int chainBottom = Math.max(floor + CHAIN_MIN_CLEARANCE, chainTop - CHAIN_LENGTH + 1);
						b.column(x, z, y0 + chainBottom, y0 + chainTop, CHAIN);
					}
					// 용암 틈: 바위 면 칸은 유리, 그 뒤 칸에 용암 (뒤 칸 둘레가 모두 바위일 때만)
					if (!inZone && !nearSpawn && side == MapThreeLayout.Region.ROCK && hash(rx, rz, 3) % LAVA_EVERY == 0) {
						lavaCrack(b, l, x, z, rx, rz, d, y0 + floor);
					}
				}
				// 벽 옆 균류 (반 블록 위에는 안 놓음)
				if (!inZone && !nearSpawn && l.halfAt(x, z) % 2 == 0 && hash(x, z, 4) % FUNGUS_EVERY == 0
						&& besideWall(l, x, z)) {
					BlockState[] kind = FUNGI[hash(x, z, 5) % FUNGI.length];
					b.set(x, y0 + floor, z, kind[0]);
					b.set(x, y0 + floor + 1, z, kind[1]);
				}
			}
		}
	}

	/** 벽, 바위, 부활 단상 바로 옆 칸인지 (길 가운데가 아님). */
	private static boolean besideWall(MapThreeLayout l, int x, int z) {
		for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
			int nx = x + d[0];
			int nz = z + d[1];
			MapThreeLayout.Region r = l.regionAt(nx, nz);
			if (l.isWall(nx, nz) || r == MapThreeLayout.Region.ROCK || r == MapThreeLayout.Region.BOUNDARY) {
				return true;
			}
		}
		return false;
	}

	/**
	 * 용암 틈 하나: 바위 면 칸 (rx, rz)의 바닥 위 1 ~ LAVA_HEIGHT칸을 유리로, 그 뒤 칸을 용암으로.
	 * 용암 칸의 둘레(옆 4칸, 위, 아래)가 모두 바위나 유리일 때만 놓아 흐르지 않고 닿을 수 없다.
	 */
	private static void lavaCrack(MapBuilder b, MapThreeLayout l, int x, int z, int rx, int rz, int[] d, int floorY) {
		int lx = rx + d[0];
		int lz = rz + d[1];
		if (l.regionAt(lx, lz) != MapThreeLayout.Region.ROCK) {
			return;
		}
		for (int[] n : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
			int nx = lx + n[0];
			int nz = lz + n[1];
			if (nx == rx && nz == rz) {
				continue;
			}
			MapThreeLayout.Region r = l.regionAt(nx, nz);
			if (r != MapThreeLayout.Region.ROCK && r != MapThreeLayout.Region.BOUNDARY) {
				return;
			}
		}
		for (int i = 1; i <= LAVA_HEIGHT; i++) {
			b.set(rx, floorY + i, rz, LAVA_GLASS);
			b.set(lx, floorY + i, lz, LAVA);
		}
	}

	/** 광장 가장자리 테두리 조각: 반지름 RIM_RADIUS 고리 위, 조각 안이면 마그마 블록 / 영혼 흙 + 영혼 불꽃 (높이 2). */
	private static void rim(MapBuilder b, int x, int z, int y0) {
		double r = Math.sqrt((double) x * x + (double) z * z);
		if (Math.round(r) != RIM_RADIUS) {
			return;
		}
		double period = 360.0 / RIM_SEGMENTS;
		double phi = Math.toDegrees(Math.atan2(z, x)) + 360 + period / 2; // 조각 가운데가 동쪽 0도에 오게 (180도 대칭)
		int segment = (int) Math.floor(phi / period);
		double within = phi - segment * period;
		if (Math.abs(within - period / 2) > RIM_SEGMENT_DEGREES / 2) {
			return;
		}
		if (segment % 2 == 0) {
			b.set(x, y0 + 1, z, RIM_MAGMA);
		} else {
			b.set(x, y0 + 1, z, RIM_SOUL_SOIL);
			b.set(x, y0 + 2, z, RIM_FIRE);
		}
	}
}

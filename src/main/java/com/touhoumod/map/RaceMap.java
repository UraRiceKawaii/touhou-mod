package com.touhoumod.map;

import com.touhoumod.race.RaceTrack;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;

import java.util.Arrays;

/**
 * 레이싱 맵: 바티칸의 오래된 골목길 느낌의 트랙 ({@link RaceMaps}가 짓는다). 길의 모양은 모두 {@link RaceTrack}에서 온다.
 *
 * <p>길과 벽은 칸마다 "길 가운데 선에서 이 블록까지의 거리"로 정한다. 길 너비 안으로 조금이라도 들어오는 블록은 벽이 되지 않으므로
 * 벽에서 튀어나온 블록이 없다. 다리 구간은 아래쪽 직선과 겹치므로 층을 둘로 나누어 짓는다.
 * 높이 y0 = 가장 낮은 길바닥 블록. 건물은 길을 따라 빈자리에 저절로 들어간다.
 */
final class RaceMap {
	/** 출발선 가운데 (트랙 좌표). */
	static final int START_X = 18;
	static final int START_Z = 60;
	/** 맵이 차지하는 범위 (트랙 좌표, 포함)와 바닥에서 비우는 높이. */
	static final int MIN_X = -8;
	static final int MAX_X = 99;
	static final int MIN_Z = -8;
	static final int MAX_Z = 91;
	static final int TOP = 34;

	private static final int SIZE_X = MAX_X - MIN_X + 1;
	private static final int SIZE_Z = MAX_Z - MIN_Z + 1;
	/** 길 위로 올라오는 벽 높이. */
	private static final int WALL_HEIGHT = 2;
	/** 다리 구간 (다리 아래 직선과 겹치는 z). */
	private static final int BRIDGE_X = 45;
	private static final int UNDER_MIN_Z = 55;
	private static final int UNDER_MAX_Z = 65;

	// ===================== 블록 =====================

	private static BlockState s(Block block) {
		return block.defaultBlockState();
	}

	private static BlockState topSlab(Block block) {
		return s(block).setValue(SlabBlock.TYPE, SlabType.TOP);
	}

	private static BlockState stair(Block block, Direction up, boolean upsideDown) {
		return s(block).setValue(StairBlock.FACING, up).setValue(StairBlock.HALF, upsideDown ? Half.TOP : Half.BOTTOM);
	}

	/** 닳은 돌길과, 같은 느낌의 반 블록. */
	private static final BlockState[] ROAD = {s(Blocks.STONE_BRICKS), s(Blocks.STONE_BRICKS), s(Blocks.ANDESITE),
			s(Blocks.POLISHED_ANDESITE), s(Blocks.CRACKED_STONE_BRICKS), s(Blocks.COBBLESTONE), s(Blocks.STONE)};
	private static final BlockState[] ROAD_SLAB = {s(Blocks.STONE_BRICK_SLAB), s(Blocks.STONE_BRICK_SLAB),
			s(Blocks.ANDESITE_SLAB), s(Blocks.POLISHED_ANDESITE_SLAB), s(Blocks.COBBLESTONE_SLAB)};
	/** 크림색 석재. */
	private static final BlockState[] CREAM = {s(Blocks.SMOOTH_SANDSTONE), s(Blocks.SMOOTH_SANDSTONE),
			s(Blocks.SANDSTONE), s(Blocks.CUT_SANDSTONE)};
	private static final BlockState[] WALL = {s(Blocks.CUT_SANDSTONE), s(Blocks.SMOOTH_SANDSTONE), s(Blocks.SMOOTH_SANDSTONE)};
	/** 건물마다 하나씩 고르는 벽 색. */
	private static final BlockState[] FACADE = {s(Blocks.SMOOTH_SANDSTONE), s(Blocks.END_STONE_BRICKS),
			s(Blocks.DYED_TERRACOTTA.white()), s(Blocks.SANDSTONE), s(Blocks.DYED_TERRACOTTA.yellow())};
	private static final BlockState TRIM = s(Blocks.SMOOTH_QUARTZ);
	private static final BlockState FILL = s(Blocks.SANDSTONE);
	private static final BlockState ROOF = s(Blocks.TERRACOTTA);
	private static final Block ROOF_STAIRS = Blocks.BRICK_STAIRS;
	private static final BlockState[] PAVING = {s(Blocks.SMOOTH_SANDSTONE), s(Blocks.CUT_SANDSTONE),
			s(Blocks.POLISHED_DIORITE)};
	private static final BlockState PILLAR = s(Blocks.QUARTZ_PILLAR);
	private static final BlockState WINDOW_LIT = s(Blocks.SHROOMLIGHT);
	private static final BlockState WINDOW_DARK = s(Blocks.CONCRETE.black());
	private static final Block[] SHUTTERS = {Blocks.SPRUCE_TRAPDOOR, Blocks.DARK_OAK_TRAPDOOR, Blocks.WARPED_TRAPDOOR};
	private static final Block[] FLOWERS = {Blocks.POTTED_RED_TULIP, Blocks.POTTED_AZALEA, Blocks.POTTED_POPPY,
			Blocks.POTTED_PINK_TULIP};
	private static final BlockState LANTERN = s(Blocks.LANTERN).setValue(LanternBlock.HANGING, false);
	/** 보이지 않는 조명. */
	private static final BlockState LIGHT = s(Blocks.LIGHT);
	private static final BlockState BLACK = s(Blocks.CONCRETE.black());
	private static final BlockState WHITE = s(Blocks.CONCRETE.white());
	private static final BlockState ARROW = s(Blocks.CONCRETE.yellow());
	private static final BlockState DOME = s(Blocks.DARK_PRISMARINE);

	// ===================== 칸 정보 =====================

	/** 한 층의 길: 칸마다 길 가운데 선에서 블록까지의 거리와 가장 가까운 s. */
	private static final class Layer {
		final double[] distance = new double[SIZE_X * SIZE_Z];
		final double[] s = new double[SIZE_X * SIZE_Z];

		Layer() {
			Arrays.fill(distance, Double.MAX_VALUE);
		}
	}

	private final MapBuilder builder;
	private final RaceTrack track = RaceTrack.get();
	private final int y0;
	/** 아래쪽 직선(다리 밑을 지나는 길)과 나머지 길. */
	private final Layer low = new Layer();
	private final Layer high = new Layer();
	/** 건물, 광장, 표지처럼 이미 쓰는 칸. */
	private final boolean[] used = new boolean[SIZE_X * SIZE_Z];

	private RaceMap(MapBuilder builder, int y0) {
		this.builder = builder;
		this.y0 = y0;
	}

	static void build(MapBuilder builder, int y0) {
		new RaceMap(builder, y0).run();
	}

	private void run() {
		measure();
		closeCorners(low);
		closeCorners(high);
		ground();
		for (int x = MIN_X; x <= MAX_X; x++) {
			for (int z = MIN_Z; z <= MAX_Z; z++) {
				road(x, z);
			}
		}
		bridge();
		startLine();
		signs();
		cathedral(27, 48);
		fountain(56, 38);
		plaza();
		houses();
		gardens();
		lamps();
		builder.arrival(START_X - 3, y0 + 1, START_Z);
	}

	private static int cell(int x, int z) {
		return (x - MIN_X) * SIZE_Z + z - MIN_Z;
	}

	private static boolean inside(int x, int z) {
		return x >= MIN_X && x <= MAX_X && z >= MIN_Z && z <= MAX_Z;
	}

	private static int hash(int x, int y, int z) {
		return MirrorBuilder.hash(x, y, z);
	}

	private static BlockState pick(BlockState[] palette, int x, int y, int z) {
		return palette[hash(x, y, z) % palette.length];
	}

	/** 길 가운데 선의 점마다 둘레 칸의 거리를 줄여 간다. */
	private void measure() {
		for (int i = 0; i < track.samples(); i++) {
			double px = track.sampleX(i);
			double pz = track.sampleZ(i);
			double at = track.sampleS(i);
			Layer layer = at < 62.0 || at > track.length() - 12.0 ? low : high;
			int reach = 9;
			for (int x = Mth.floor(px) - reach; x <= px + reach; x++) {
				for (int z = Mth.floor(pz) - reach; z <= pz + reach; z++) {
					if (!inside(x, z)) {
						continue;
					}
					double dx = Math.max(0.0, Math.abs(x - px) - 0.5);
					double dz = Math.max(0.0, Math.abs(z - pz) - 0.5);
					double d = Math.sqrt(dx * dx + dz * dz);
					int c = cell(x, z);
					if (d < layer.distance[c]) {
						layer.distance[c] = d;
						layer.s[c] = at;
					}
				}
			}
		}
	}

	/** 대각선으로 꺾이는 곳에도 틈이 없게, 길과 모서리만 닿는 칸도 벽으로 만든다. */
	private static void closeCorners(Layer layer) {
		double[] distance = layer.distance.clone();
		for (int x = MIN_X + 1; x < MAX_X; x++) {
			for (int z = MIN_Z + 1; z < MAX_Z; z++) {
				int c = cell(x, z);
				for (int k = 0; k < 9 && !isRoad(distance[c]) && !isWall(layer.distance[c]); k++) {
					int near = cell(x + k / 3 - 1, z + k % 3 - 1);
					if (isRoad(distance[near])) {
						layer.distance[c] = RaceTrack.HALF_WIDTH + 0.9;
						layer.s[c] = layer.s[near];
					}
				}
			}
		}
	}

	/** 이 거리보다 가까우면 길, {@link #isWall}까지가 벽. */
	private static boolean isRoad(double distance) {
		return distance < RaceTrack.HALF_WIDTH - 1.0E-6;
	}

	private static boolean isWall(double distance) {
		return !isRoad(distance) && distance < RaceTrack.HALF_WIDTH + 1.0 - 1.0E-6;
	}

	private double distance(int x, int z) {
		return inside(x, z) ? Math.min(low.distance[cell(x, z)], high.distance[cell(x, z)]) : Double.MAX_VALUE;
	}

	private boolean isTrack(int x, int z) {
		double d = distance(x, z);
		return isRoad(d) || isWall(d);
	}

	/** 아무것도 없는 칸인지. */
	private boolean free(int x, int z) {
		return inside(x, z) && !used[cell(x, z)] && !isTrack(x, z);
	}

	private void use(int x1, int z1, int x2, int z2) {
		for (int x = Math.max(x1, MIN_X); x <= Math.min(x2, MAX_X); x++) {
			for (int z = Math.max(z1, MIN_Z); z <= Math.min(z2, MAX_Z); z++) {
				used[cell(x, z)] = true;
			}
		}
	}

	private void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
		for (int x = x1; x <= x2; x++) {
			for (int z = z1; z <= z2; z++) {
				builder.column(x, z, y1, y2, state);
			}
		}
	}

	// ===================== 땅, 길, 벽 =====================

	/** 터를 닦는다: 바닥을 깔고 위를 비운다. 가장자리는 낮은 담. */
	private void ground() {
		for (int x = MIN_X; x <= MAX_X; x++) {
			for (int z = MIN_Z; z <= MAX_Z; z++) {
				builder.set(x, y0 - 1, z, FILL);
				builder.set(x, y0, z, hash(x, 3, z) % 5 == 0 ? s(Blocks.MOSS_BLOCK) : s(Blocks.GRASS_BLOCK));
				builder.column(x, z, y0 + 1, y0 + TOP, MapBuilder.AIR);
				if (x == MIN_X || x == MAX_X || z == MIN_Z || z == MAX_Z) {
					builder.column(x, z, y0, y0 + 4, pick(CREAM, x, 1, z)); // 잔디 위에 지으면 잔디가 흙이 되어 되돌려지지 않는다
					used[cell(x, z)] = true;
				}
			}
		}
	}

	private void road(int x, int z) {
		int c = cell(x, z);
		double a = low.distance[c];
		double b = high.distance[c];
		boolean lowPart = isRoad(a) || isWall(a);
		boolean highPart = isRoad(b) || isWall(b);
		if (lowPart && highPart && Math.abs(track.height(low.s[c]) - track.height(high.s[c])) < 2.0) {
			// 두 층이 이어지는 곳: 더 가까운 쪽 하나만
			lowPart = a <= b;
			highPart = !lowPart;
		}
		if (lowPart) {
			column(x, z, low, false);
		}
		if (highPart) {
			column(x, z, high, lowPart || x >= BRIDGE_X - 5 && x <= BRIDGE_X + 5 && z >= UNDER_MIN_Z && z <= UNDER_MAX_Z);
		}
	}

	/** 길이나 벽 한 칸. 높은 길은 아래를 돌로 채우고, over면 아래 길이 지나가게 비워 둔다. */
	private void column(int x, int z, Layer layer, boolean over) {
		int c = cell(x, z);
		double surface = track.surface(layer.s[c]);
		int full = Mth.floor(surface); // 꽉 찬 블록이 올라오는 높이
		boolean half = surface > full;
		int top = y0 + full;
		if (!over) {
			for (int y = y0; y < top; y++) {
				builder.set(x, y, z, pick(CREAM, x, y, z));
			}
		}
		if (isRoad(layer.distance[c])) {
			builder.set(x, top, z, pick(ROAD, x, top, z));
			if (half) {
				builder.set(x, top + 1, z, pick(ROAD_SLAB, x, top, z));
			}
			return;
		}
		// 경사진 커브의 안쪽 벽 한 칸은 길게 도는 길과 맞닿으므로, 둘레에서 가장 높은 길에 맞춘다
		double beside = surface;
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				if (inside(x + dx, z + dz) && isRoad(layer.distance[cell(x + dx, z + dz)])) {
					beside = Math.max(beside, track.surface(layer.s[cell(x + dx, z + dz)]));
				}
			}
		}
		int wallTop = y0 + Mth.ceil(beside) + WALL_HEIGHT;
		for (int y = top; y <= wallTop; y++) {
			builder.set(x, y, z, pick(WALL, x, y, z));
		}
	}

	/** 다리: 아래 길 위의 아치. 바닥 밑 한 줄에만 가장자리 아치 돌을 두어 아래 길에서 6블록 이상 비운다. */
	private void bridge() {
		int deck = y0 + 8;
		for (int x = BRIDGE_X - 5; x <= BRIDGE_X + 5; x++) {
			boolean face = Math.abs(x - BRIDGE_X) == 5;
			for (int z : new int[]{UNDER_MIN_Z, UNDER_MAX_Z}) { // 아래 길의 벽 위로 이어지는 교각
				builder.column(x, z, y0, deck - 1, face ? s(Blocks.CUT_SANDSTONE) : FILL);
			}
			builder.set(x, deck - 1, UNDER_MIN_Z + 1, stair(Blocks.SANDSTONE_STAIRS, Direction.NORTH, true));
			builder.set(x, deck - 1, UNDER_MAX_Z - 1, stair(Blocks.SANDSTONE_STAIRS, Direction.SOUTH, true));
			if (face) { // 겉면: 아치 위 돌림띠
				for (int z = UNDER_MIN_Z + 1; z < UNDER_MAX_Z; z++) {
					builder.set(x, deck, z, (z & 1) == 0 ? s(Blocks.CHISELED_SANDSTONE) : s(Blocks.CUT_SANDSTONE));
				}
			}
		}
		// 다리 양쪽 옹벽의 장식 아치 (막힌 아치)
		for (int x : new int[]{BRIDGE_X - 5, BRIDGE_X + 5}) {
			Direction out = x < BRIDGE_X ? Direction.WEST : Direction.EAST;
			for (int z = UNDER_MIN_Z - 2; z >= 46; z -= 4) {
				for (int k = 0; k < 2; k++) {
					builder.column(x, z - k, y0 + 1, y0 + 4, s(Blocks.STONE_BRICKS));
					builder.set(x, y0 + 5, z - k, stair(Blocks.SANDSTONE_STAIRS, k == 0 ? Direction.SOUTH : Direction.NORTH, true));
				}
				int lamp = x + out.getStepX();
				if (free(lamp, z + 1)) {
					builder.set(lamp, y0 + 4, z + 1, wallTorch(out));
				}
			}
		}
	}

	private static BlockState wallTorch(Direction out) {
		return s(Blocks.WALL_TORCH).setValue(WallTorchBlock.FACING, out);
	}

	/** 출발선: 흑백 체크무늬 두 줄과 아치 게이트. */
	private void startLine() {
		for (int x = START_X; x <= START_X + 1; x++) {
			for (int z = START_Z - 4; z <= START_Z + 4; z++) {
				builder.set(x, y0, z, (x + z & 1) == 0 ? BLACK : WHITE);
			}
		}
		for (int z : new int[]{START_Z - 5, START_Z + 5}) {
			fill(START_X, y0 + 1, z, START_X + 1, y0 + 7, z, PILLAR);
		}
		for (int x = START_X; x <= START_X + 1; x++) {
			builder.set(x, y0 + 7, START_Z - 4, stair(Blocks.SMOOTH_QUARTZ_STAIRS, Direction.NORTH, true));
			builder.set(x, y0 + 7, START_Z + 4, stair(Blocks.SMOOTH_QUARTZ_STAIRS, Direction.SOUTH, true));
			for (int z = START_Z - 5; z <= START_Z + 5; z++) {
				builder.set(x, y0 + 8, z, TRIM);
				builder.set(x, y0 + 9, z, (x + z & 1) == 0 ? BLACK : WHITE);
				builder.set(x, y0 + 10, z, s(Blocks.SMOOTH_QUARTZ_SLAB));
			}
			builder.set(x, y0 + 11, START_Z, s(Blocks.GOLD_BLOCK));
			for (int z : new int[]{START_Z - 5, START_Z + 5}) {
				builder.set(x, y0 + 11, z, LANTERN);
			}
		}
		builder.set(START_X, y0 + 10, START_Z, TRIM);
		builder.set(START_X + 1, y0 + 10, START_Z, TRIM);
	}

	// ===================== 커브 표지 =====================

	/** 커브마다 들어오는 사람 정면의 벽 뒤에 도는 쪽을 가리키는 화살표(>>)를 세운다. */
	private void signs() {
		for (RaceTrack.Curve curve : track.curves()) {
			int fx = (int) Math.round(curve.inX());
			int fz = (int) Math.round(curve.inZ());
			int tx = (int) Math.round(curve.outX());
			int tz = (int) Math.round(curve.outZ());
			double r = curve.radius();
			double ahead = Math.sqrt(Mth.square(r + RaceTrack.HALF_WIDTH) - r * r);
			// 들어오는 길의 가운데에서 도는 쪽의 반대로 조금 치우친 자리 (도는 쪽에는 다음 길이 있다)
			for (int step = (int) Math.ceil(ahead); step < ahead + 5; step++) {
				int x = (int) Math.round(curve.x()) + fx * step - tx;
				int z = (int) Math.round(curve.z()) + fz * step - tz;
				if (signFits(x, z, tx, tz)) {
					sign(x, z, fx, fz, tx, tz, curve);
					break;
				}
			}
		}
	}

	private boolean signFits(int x, int z, int tx, int tz) {
		for (int k = -3; k <= 3; k++) {
			if (!inside(x + tx * k, z + tz * k) || isRoad(distance(x + tx * k, z + tz * k))) {
				return false;
			}
		}
		return true;
	}

	private void sign(int x, int z, int fx, int fz, int tx, int tz, RaceTrack.Curve curve) {
		double s = track.locate(curve.x(), y0, curve.z()).s();
		int base = y0 + Mth.ceil(track.height(s + curve.radius() * 0.8)) + WALL_HEIGHT + 1;
		for (int k = -3; k <= 3; k++) {
			int bx = x + tx * k;
			int bz = z + tz * k;
			if (!isTrack(bx, bz)) {
				builder.column(bx, bz, y0, base - 1, FILL);
			}
			for (int row = 0; row < 5; row++) {
				// ">>": 가운데 줄로 갈수록 도는 쪽으로 앞선다
				int column = k + 3 - (2 - Math.abs(row - 2));
				boolean on = column == 0 || column == 4;
				builder.set(bx, base + row, bz, on ? ARROW : BLACK);
			}
			builder.set(bx, base + 5, bz, TRIM);
			if (inside(bx, bz)) {
				used[cell(bx, bz)] = true;
			}
		}
	}

	// ===================== 큰 건물과 광장 =====================

	/** 돔 성당: 둥근 몸통, 기둥, 돔, 금빛 꼭대기. */
	private void cathedral(int cx, int cz) {
		use(cx - 10, cz - 6, cx + 10, cz + 6);
		for (int x = cx - 10; x <= cx + 10; x++) {
			for (int z = cz - 6; z <= cz + 6; z++) {
				if (!isTrack(x, z)) {
					builder.set(x, y0, z, pick(PAVING, x, 0, z));
				}
			}
		}
		int drum = y0 + 12;
		for (int x = cx - 5; x <= cx + 5; x++) {
			for (int z = cz - 5; z <= cz + 5; z++) {
				double d = Math.hypot(x - cx, z - cz);
				if (d > 5.4) {
					continue;
				}
				boolean edge = d > 4.5;
				double angle = Math.toDegrees(Math.atan2(z - cz, x - cx)) + 360.0;
				boolean column = edge && angle % 45.0 < 12.0;
				builder.column(x, z, y0 + 1, drum, column ? PILLAR : edge ? pick(CREAM, x, 5, z) : FILL);
				if (edge && !column) {
					for (int y : new int[]{y0 + 4, y0 + 5, y0 + 9, y0 + 10}) {
						builder.set(x, y, z, WINDOW_LIT);
					}
				}
				builder.set(x, drum + 1, z, TRIM);
				// 돔: 반지름 5의 반구
				double rise = Math.sqrt(Math.max(0.0, 5.4 * 5.4 - d * d)) * 1.1;
				builder.column(x, z, drum + 2, drum + 1 + (int) Math.round(rise), DOME);
			}
		}
		int top = drum + 7;
		for (int[] o : new int[][]{{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
			builder.column(cx + o[0], cz + o[1], top, top + 1, TRIM);
		}
		builder.set(cx, top + 2, cz, s(Blocks.GOLD_BLOCK));
		builder.set(cx, top + 3, cz, s(Blocks.LIGHTNING_ROD.weathering().unaffected()));
		// 양옆 날개 건물
		house(cx - 10, cz - 3, cx - 6, cz + 3, 0, 2, 0);
		house(cx + 6, cz - 3, cx + 9, cz + 3, 0, 2, 0);
	}

	/** 분수와 오벨리스크. */
	private void fountain(int cx, int cz) {
		for (int x = cx - 6; x <= cx + 6; x++) {
			for (int z = cz - 11; z <= cz + 16; z++) {
				if (!free(x, z)) {
					continue;
				}
				used[cell(x, z)] = true;
				builder.set(x, y0, z, pick(PAVING, x, 0, z));
				double d = Math.hypot(x - cx, z - cz);
				if (d <= 4.5) {
					builder.set(x, y0 + 1, z, d > 3.5 ? TRIM : s(Blocks.WATER));
				}
			}
		}
		fill(cx - 1, y0 + 1, cz - 1, cx + 1, y0 + 2, cz + 1, TRIM);
		builder.column(cx, cz, y0 + 3, y0 + 12, s(Blocks.CUT_RED_SANDSTONE));
		builder.set(cx, y0 + 13, cz, s(Blocks.GOLD_BLOCK));
		for (int[] o : new int[][]{{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
			builder.set(cx + o[0], y0 + 3, cz + o[1], LANTERN);
		}
	}

	/** 아래쪽 직선 동쪽의 광장: 길 남쪽의 넓은 바닥과 두 줄 열주 회랑. */
	private void plaza() {
		for (int x = 52; x <= 80; x++) {
			for (int z = 66; z <= 80; z++) {
				if (free(x, z)) {
					used[cell(x, z)] = true;
					builder.set(x, y0, z, (x + z) % 4 == 0 ? s(Blocks.POLISHED_DIORITE) : pick(PAVING, x, 0, z));
				}
			}
		}
		for (int x = 53; x <= 78; x++) {
			for (int z = 69; z <= 74; z++) {
				builder.set(x, y0 + 8, z, z == 69 || z == 74 ? s(Blocks.CHISELED_SANDSTONE) : s(Blocks.SMOOTH_SANDSTONE));
				builder.set(x, y0 + 9, z, z == 69 ? stair(ROOF_STAIRS, Direction.SOUTH, false)
						: z == 74 ? stair(ROOF_STAIRS, Direction.NORTH, false) : ROOF);
				if (z > 69 && z < 74) {
					builder.set(x, y0 + 10, z, z == 70 ? stair(ROOF_STAIRS, Direction.SOUTH, false)
							: z == 73 ? stair(ROOF_STAIRS, Direction.NORTH, false) : ROOF);
				}
			}
			if ((x - 53) % 5 == 0) {
				for (int z : new int[]{69, 74}) {
					builder.set(x, y0 + 1, z, s(Blocks.CHISELED_QUARTZ_BLOCK));
					builder.column(x, z, y0 + 2, y0 + 6, PILLAR);
					builder.set(x, y0 + 7, z, s(Blocks.CHISELED_QUARTZ_BLOCK));
				}
				builder.set(x, y0 + 7, 71, s(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
			}
		}
	}

	// ===================== 골목 건물 =====================

	/** 벽에 붙은 빈자리마다 2~3층 건물을 채운다: 큰 자리부터. */
	private void houses() {
		int[][] sizes = {{8, 7}, {7, 8}, {7, 6}, {6, 7}, {6, 5}, {5, 6}, {5, 5}, {4, 5}, {5, 4}};
		for (int[] size : sizes) {
			for (int x = MIN_X + 1; x + size[0] <= MAX_X; x++) {
				for (int z = MIN_Z + 1; z + size[1] <= MAX_Z; z++) {
					int x2 = x + size[0] - 1;
					int z2 = z + size[1] - 1;
					double nearest = lot(x, z, x2, z2);
					if (nearest >= RaceTrack.HALF_WIDTH + 1.0 && nearest < RaceTrack.HALF_WIDTH + 2.5) {
						int seed = hash(x, size[0], z);
						int ground = Mth.ceil(roadHeight(x, z, x2, z2));
						house(x, z, x2, z2, ground, 2 + seed % 2, seed);
						use(x, z, x2, z2);
					}
				}
			}
		}
	}

	/** 이 자리가 모두 비었으면 길 가운데 선까지의 가장 가까운 거리, 아니면 -1. */
	private double lot(int x1, int z1, int x2, int z2) {
		double nearest = Double.MAX_VALUE;
		for (int x = x1; x <= x2; x++) {
			for (int z = z1; z <= z2; z++) {
				if (!free(x, z)) {
					return -1.0;
				}
				nearest = Math.min(nearest, distance(x, z));
			}
		}
		return nearest;
	}

	private double roadHeight(int x1, int z1, int x2, int z2) {
		double best = Double.MAX_VALUE;
		double height = 0.0;
		for (int x = x1; x <= x2; x++) {
			for (int z = z1; z <= z2; z++) {
				int c = cell(x, z);
				Layer layer = low.distance[c] < high.distance[c] ? low : high;
				if (layer.distance[c] < best) {
					best = layer.distance[c];
					height = track.height(layer.s[c]);
				}
			}
		}
		return height;
	}

	/** 건물 하나: 기단, 층마다 아치 창문과 덧문, 발코니와 화분, 테라코타 지붕. 속은 채운다 (몹이 생기지 않게). */
	private void house(int x1, int z1, int x2, int z2, int ground, int floors, int seed) {
		BlockState wall = FACADE[seed % FACADE.length];
		int base = y0 + ground;
		int top = base + floors * 4;
		for (int x = x1; x <= x2; x++) {
			for (int z = z1; z <= z2; z++) {
				boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
				boolean corner = (x == x1 || x == x2) && (z == z1 || z == z2);
				builder.column(x, z, y0, base, pick(CREAM, x, 2, z));
				builder.column(x, z, base + 1, top, corner ? s(Blocks.CUT_SANDSTONE) : edge ? wall : FILL);
				if (edge) {
					for (int floor = 1; floor <= floors; floor++) {
						builder.set(x, base + floor * 4, z, floor == floors ? TRIM : s(Blocks.CUT_SANDSTONE));
					}
				}
			}
		}
		for (Direction side : Direction.Plane.HORIZONTAL) {
			facade(x1, z1, x2, z2, base, floors, seed, side);
		}
		roof(x1, z1, x2, z2, top + 1);
	}

	/** 건물의 한 면. 바로 앞이 길이면 아무것도 내밀지 않는다. */
	private void facade(int x1, int z1, int x2, int z2, int base, int floors, int seed, Direction side) {
		boolean alongX = side.getAxis() == Direction.Axis.Z;
		int width = alongX ? x2 - x1 + 1 : z2 - z1 + 1;
		int startX = side == Direction.EAST ? x2 : x1;
		int startZ = side == Direction.SOUTH ? z2 : z1;
		int ax = alongX ? 1 : 0;
		int az = alongX ? 0 : 1;
		Direction along = alongX ? Direction.EAST : Direction.SOUTH;
		Block shutter = SHUTTERS[seed / 7 % SHUTTERS.length];
		int[] windows = width >= 7 ? new int[]{1, width - 3} : new int[]{(width - 2) / 2};
		for (int floor = 0; floor < floors; floor++) {
			int y = base + floor * 4;
			for (int w : windows) {
				int h = hash(startX + w * ax, floor, startZ + w * az);
				BlockState glass = h % 3 == 0 ? WINDOW_DARK : WINDOW_LIT;
				for (int k = 0; k < 2; k++) {
					int x = startX + (w + k) * ax;
					int z = startZ + (w + k) * az;
					builder.set(x, y + 1, z, floor == 0 ? s(Blocks.DARK_OAK_PLANKS) : glass);
					builder.set(x, y + 2, z, floor == 0 ? s(Blocks.DARK_OAK_PLANKS) : glass);
					// 아치: 거꾸로 놓은 계단 두 개
					builder.set(x, y + 3, z, stair(Blocks.SMOOTH_SANDSTONE_STAIRS, k == 0 ? along.getOpposite() : along, true));
				}
				if (floor == 0) {
					continue;
				}
				boolean balcony = floor == 1 && h % 2 == 0;
				for (int k = -1; k <= 2; k++) {
					int x = startX + (w + k) * ax + side.getStepX();
					int z = startZ + (w + k) * az + side.getStepZ();
					if (!inside(x, z) || isRoad(distance(x, z)) || used[cell(x, z)]) {
						continue;
					}
					if (k == -1 || k == 2) {
						for (int up = 1; up <= 2; up++) {
							setIfAir(x, y + up, z, s(shutter).setValue(TrapDoorBlock.FACING, side)
									.setValue(TrapDoorBlock.OPEN, true));
						}
					} else if (balcony && builder.get(x, y, z).isAir()) {
						builder.set(x, y, z, topSlab(Blocks.SMOOTH_SANDSTONE_SLAB));
						setIfAir(x, y + 1, z, s(FLOWERS[(h / 5 + k) % FLOWERS.length]));
					}
				}
			}
			// 벽등
			int mid = width / 2;
			int x = startX + mid * ax + side.getStepX();
			int z = startZ + mid * az + side.getStepZ();
			if (width >= 7 && floor > 0 && inside(x, z) && !isRoad(distance(x, z)) && !used[cell(x, z)]) {
				setIfAir(x, y + 2, z, wallTorch(side));
			}
		}
	}

	/** 사방으로 기운 지붕. */
	private void roof(int x1, int z1, int x2, int z2, int y) {
		while (x1 <= x2 && z1 <= z2) {
			boolean flat = x2 - x1 < 2 || z2 - z1 < 2;
			for (int x = x1; x <= x2; x++) {
				for (int z = z1; z <= z2; z++) {
					BlockState state = ROOF;
					if (flat) {
						state = s(Blocks.BRICK_SLAB);
					} else if (z == z1) {
						state = corner(stair(ROOF_STAIRS, Direction.SOUTH, false), x == x1 ? StairsShape.OUTER_LEFT
								: x == x2 ? StairsShape.OUTER_RIGHT : StairsShape.STRAIGHT);
					} else if (z == z2) {
						state = corner(stair(ROOF_STAIRS, Direction.NORTH, false), x == x1 ? StairsShape.OUTER_RIGHT
								: x == x2 ? StairsShape.OUTER_LEFT : StairsShape.STRAIGHT);
					} else if (x == x1) {
						state = stair(ROOF_STAIRS, Direction.EAST, false);
					} else if (x == x2) {
						state = stair(ROOF_STAIRS, Direction.WEST, false);
					}
					builder.set(x, y, z, state);
				}
			}
			if (flat) {
				return;
			}
			x1++;
			z1++;
			x2--;
			z2--;
			y++;
		}
	}

	private static BlockState corner(BlockState stairs, StairsShape shape) {
		return stairs.setValue(StairBlock.SHAPE, shape);
	}

	// ===================== 남은 땅, 조명 =====================

	/** 건물이 들어가지 않은 좁은 땅: 사이프러스와 화단. 길 쪽 벽보다 높게 자라도 길로 나오지 않는다. */
	private void gardens() {
		for (int x = MIN_X + 1; x < MAX_X; x++) {
			for (int z = MIN_Z + 1; z < MAX_Z; z++) {
				if (!free(x, z)) {
					continue;
				}
				int h = hash(x, 11, z);
				if (h % 9 == 0) {
					int height = 6 + h / 9 % 4;
					builder.set(x, y0, z, s(Blocks.PODZOL));
					builder.column(x, z, y0 + 1, y0 + 2, s(Blocks.SPRUCE_LOG));
					builder.column(x, z, y0 + 3, y0 + 2 + height, MapDecor.leaves(Blocks.SPRUCE_LEAVES));
				} else if (h % 9 < 3) {
					builder.set(x, y0 + 1, z, MapDecor.leaves(Blocks.FLOWERING_AZALEA_LEAVES));
				}
			}
		}
	}

	/** 벽 위의 등불과 보이지 않는 조명. 맵 어디에도 몹이 생길 만큼 어두운 곳이 없게 한다. */
	private void lamps() {
		int count = (int) Math.round(track.length() / 6.0);
		for (int i = 0; i < count; i++) {
			double s = track.length() * i / count;
			int road = y0 + Mth.ceil(track.surface(s));
			light(Mth.floor(track.x(s, 0.0) + 0.5), road + 4, Mth.floor(track.z(s, 0.0) + 0.5));
			for (int side = -1; side <= 1; side += 2) {
				int x = Mth.floor(track.x(s, side * 5.0) + 0.5);
				int z = Mth.floor(track.z(s, side * 5.0) + 0.5);
				if (!inside(x, z) || !isWall(distance(x, z))) {
					continue;
				}
				for (int y = road + WALL_HEIGHT; y <= road + WALL_HEIGHT + 2; y++) {
					if (builder.get(x, y, z).isAir() && !builder.get(x, y - 1, z).isAir()) {
						builder.set(x, y, z, LANTERN);
						break;
					}
				}
			}
		}
		for (int x = MIN_X + 2; x <= MAX_X; x += 5) {
			for (int z = MIN_Z + 2; z <= MAX_Z; z += 5) {
				int y = y0 + TOP - 2;
				while (y > y0 && builder.get(x, y, z).isAir()) {
					y--;
				}
				light(x, y + 2, z);
			}
		}
	}

	private void light(int x, int y, int z) {
		setIfAir(x, y, z, LIGHT);
	}

	/** 빈칸에만 놓는다 (길 옆 벽을 덮어쓰지 않게). */
	private void setIfAir(int x, int y, int z, BlockState state) {
		if (builder.get(x, y, z).isAir()) {
			builder.set(x, y, z, state);
		}
	}
}

package com.touhoumod.map;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * 신사 맵 장식 조각 (석등, 도리이, 고마이누, 데미즈야, 나무, 울타리 등). 모두 {@link MirrorBuilder}로 놓으므로
 * 서쪽 자리 하나만 주면 동쪽에도 거울로 생긴다. 높이 h는 장식이 올라설 바닥 블록의 높이 (장식은 h + 1부터).
 * 엔티티(액자, 갑옷 거치대)는 쓰지 않는다: 맵을 되돌릴 때 블록만 되돌아가기 때문.
 */
final class MapDecor {
	// 도리이
	static final BlockState TORII_RED = Blocks.CONCRETE.red().defaultBlockState();
	static final BlockState TORII_BLACK = Blocks.POLISHED_BLACKSTONE.defaultBlockState();
	static final BlockState TORII_BLACK_SLAB = Blocks.POLISHED_BLACKSTONE_SLAB.defaultBlockState();
	static final BlockState TORII_PLAQUE = Blocks.DARK_OAK_PLANKS.defaultBlockState();
	// 석등, 석상
	static final BlockState LANTERN_POST = Blocks.ANDESITE_WALL.defaultBlockState();
	static final BlockState LANTERN = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false);
	static final BlockState LANTERN_CAP = Blocks.POLISHED_ANDESITE_SLAB.defaultBlockState();
	static final BlockState STATUE_BASE = Blocks.POLISHED_ANDESITE.defaultBlockState();
	static final BlockState STATUE_BODY = Blocks.ANDESITE.defaultBlockState();
	static final BlockState STATUE_STAIRS = Blocks.ANDESITE_STAIRS.defaultBlockState();
	static final BlockState STATUE_HEAD = Blocks.POLISHED_ANDESITE_STAIRS.defaultBlockState();
	// 나무 장식
	static final BlockState POST = Blocks.SPRUCE_FENCE.defaultBlockState();
	static final BlockState SMALL_ROOF = Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState();
	static final BlockState WATER_BASIN = Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3);
	static final BlockState EMA = Blocks.SPRUCE_TRAPDOOR.defaultBlockState();
	static final BlockState RACK_TOP = Blocks.SPRUCE_SLAB.defaultBlockState();
	static final BlockState PAPER = Blocks.CARPET.white().defaultBlockState();
	static final BlockState ROPE = Blocks.WOOL.white().defaultBlockState();
	static final BlockState ROPE_TASSEL = Blocks.WOOL_SLAB.white().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
	static final BlockState SAKE_BARREL = Blocks.BARREL.defaultBlockState();

	private MapDecor() {
	}

	/** 사라지지 않는 나뭇잎. */
	static BlockState leaves(Block block) {
		BlockState state = block.defaultBlockState();
		return state.hasProperty(LeavesBlock.PERSISTENT) ? state.setValue(LeavesBlock.PERSISTENT, true) : state;
	}

	static BlockState log(Block block, Direction.Axis axis) {
		BlockState state = block.defaultBlockState();
		return state.hasProperty(RotatedPillarBlock.AXIS) ? state.setValue(RotatedPillarBlock.AXIS, axis) : state;
	}

	static BlockState stairs(BlockState stairs, Direction up) {
		return stairs.setValue(StairBlock.FACING, up);
	}

	/** 석등 (높이 3): 돌 기둥, 등불, 돌 덮개. */
	static void stoneLantern(MirrorBuilder m, int x, int h, int z) {
		m.set(x, h + 1, z, LANTERN_POST);
		m.set(x, h + 2, z, LANTERN);
		m.set(x, h + 3, z, LANTERN_CAP);
	}

	/**
	 * 도리이 (x = 0 가운데, z 줄에 가로로). 기둥은 x = ±pillarX, 높이 pillarHeight.
	 * 위로 누키(기둥 사이 가로대, 기둥 꼭대기 두 칸 아래, 기둥 밖으로 1칸), 현판(누키와 시마키 사이 가운데),
	 * 시마키(빨간 윗가로대, 기둥 밖으로 overhang - 1칸), 카사기(검은 갓돌, 기둥 밖으로 overhang칸), 끝이 들린 반 블록.
	 * 전체 높이 = pillarHeight + 3. 누키 아래로 pillarHeight - 3칸이 트여 있다.
	 */
	static void torii(MirrorBuilder m, int z, int pillarX, int pillarHeight, int overhang, int h) {
		int px = -pillarX;
		int top = h + pillarHeight;
		m.set(px, h + 1, z, TORII_BLACK); // 기둥 밑동
		m.column(px, z, h + 2, top, TORII_RED);
		for (int x = px - 1; x <= 0; x++) {
			m.set(x, top - 2, z, TORII_RED); // 누키
		}
		for (int x = px - (overhang - 1); x <= 0; x++) {
			m.set(x, top + 1, z, TORII_RED); // 시마키
		}
		for (int x = px - overhang; x <= 0; x++) {
			m.set(x, top + 2, z, TORII_BLACK); // 카사기
		}
		m.set(px - overhang, top + 3, z, TORII_BLACK_SLAB); // 들린 끝
		m.column(0, z, top - 1, top, TORII_PLAQUE); // 현판 (가운데, 누키와 시마키 사이)
	}

	/**
	 * 고마이누 (높이 3): (x, zBack)~(x, zBack + 1) 받침 위에 몸, 앞다리, 머리. 머리는 faceTo(서쪽 기준) 쪽을 본다.
	 * 동쪽 짝은 거울로 놓여 서로 마주 본다.
	 */
	static void komainu(MirrorBuilder m, int x, int zBack, int h, Direction faceTo) {
		int zFront = zBack + 1;
		m.set(x, h + 1, zBack, STATUE_BASE);
		m.set(x, h + 1, zFront, STATUE_BASE);
		m.set(x, h + 2, zBack, STATUE_BODY);
		m.set(x, h + 2, zFront, stairs(STATUE_STAIRS, Direction.NORTH)); // 앞다리 (남쪽이 낮음)
		m.set(x, h + 3, zFront, stairs(STATUE_HEAD, faceTo.getOpposite()));
	}

	/** 데미즈야 (높이 3): minX ~ minX + 3, minZ ~ minZ + 2. 네 귀퉁이 나무 기둥, 가운데 물 돌통 두 개, 위에 기와 지붕. */
	static void temizuya(MirrorBuilder m, int minX, int minZ, int h) {
		int maxX = minX + 3;
		int maxZ = minZ + 2;
		for (int x : new int[] {minX, maxX}) {
			for (int z : new int[] {minZ, maxZ}) {
				m.column(x, z, h + 1, h + 2, POST);
			}
		}
		m.set(minX + 1, h + 1, minZ + 1, WATER_BASIN);
		m.set(minX + 2, h + 1, minZ + 1, WATER_BASIN);
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				m.set(x, h + 3, z, SMALL_ROOF);
			}
		}
	}

	/** 화분 하나. */
	static void pot(MirrorBuilder m, int x, int h, int z, Block pottedPlant) {
		m.set(x, h + 1, z, pottedPlant.defaultBlockState());
	}

	/** 울타리 한 줄 (x 또는 z가 같은 직선, 이어진 모양). */
	static void fenceRun(MirrorBuilder m, int x1, int z1, int x2, int z2, int y, BlockState fence) {
		boolean alongX = z1 == z2;
		int from = alongX ? Math.min(x1, x2) : Math.min(z1, z2);
		int to = alongX ? Math.max(x1, x2) : Math.max(z1, z2);
		for (int i = from; i <= to; i++) {
			BlockState state = fence;
			if (alongX) {
				state = state.setValue(CrossCollisionBlock.WEST, i > from).setValue(CrossCollisionBlock.EAST, i < to);
				m.set(i, y, z1, state);
			} else {
				state = state.setValue(CrossCollisionBlock.NORTH, i > from).setValue(CrossCollisionBlock.SOUTH, i < to);
				m.set(x1, y, i, state);
			}
		}
	}

	/** 에마 걸이 (높이 3): z1 ~ z2 줄 양 끝 기둥, 위 나무판, 그 사이에 걸린 에마. 에마 앞면은 faceTo 쪽. */
	static void emaRack(MirrorBuilder m, int x, int z1, int z2, int h, Direction faceTo) {
		m.column(x, z1, h + 1, h + 2, POST);
		m.column(x, z2, h + 1, h + 2, POST);
		for (int z = z1; z <= z2; z++) {
			m.set(x, h + 3, z, RACK_TOP);
		}
		BlockState ema = EMA.setValue(TrapDoorBlock.FACING, faceTo).setValue(TrapDoorBlock.OPEN, true)
				.setValue(TrapDoorBlock.HALF, Half.TOP);
		for (int z = z1 + 1; z < z2; z++) {
			m.set(x, h + 2, z, ema);
		}
	}

	/** 오미쿠지 걸이 (높이 2): z1 ~ z2 줄 나무 울타리 위에 묶은 흰 종이. */
	static void omikuji(MirrorBuilder m, int x, int z1, int z2, int h) {
		fenceRun(m, x, z1, x, z2, h + 1, POST);
		for (int z = z1; z <= z2; z++) {
			m.set(x, h + 2, z, PAPER);
		}
	}

	/** 봉납 술통 더미 (높이 2): x1 ~ x2, z 줄. 아래 줄 전부, 위 줄은 양 끝을 뺀 칸. 뚜껑은 faceTo 쪽. */
	static void sakeBarrels(MirrorBuilder m, int x1, int x2, int z, int h, Direction faceTo) {
		BlockState barrel = SAKE_BARREL.setValue(BarrelBlock.FACING, faceTo);
		for (int x = x1; x <= x2; x++) {
			m.set(x, h + 1, z, barrel);
			if (x > x1 && x < x2) {
				m.set(x, h + 2, z, barrel);
			}
		}
	}

	/**
	 * 작은 나무 (벚나무, 단풍나무): 줄기 trunkHeight칸, 위에 둥근 잎 덩어리 (반지름 2, 꼭대기는 1).
	 * 잎은 빈 칸에만 놓는다. leaves 팔레트에서 칸마다 골라 색을 섞는다.
	 */
	static void tree(MirrorBuilder m, int x, int h, int z, BlockState log, BlockState[] leaves, int trunkHeight) {
		int top = h + trunkHeight;
		for (int dy = -1; dy <= 2; dy++) {
			int r = dy <= 0 ? 2 : 1;
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					if (r == 2 && Math.abs(dx) == 2 && Math.abs(dz) == 2) {
						continue;
					}
					int lx = x + dx;
					if (lx > 0) {
						continue; // 가운데 줄 넘어(동쪽)는 거울이 채운다
					}
					m.setIfAir(lx, top + dy, z + dz, MirrorBuilder.pick(leaves, lx, top + dy, z + dz));
				}
			}
		}
		m.column(x, z, h + 1, top, log);
	}

	/**
	 * 신목 (굵은 고목): 2×2 줄기 (x ~ x + 1, z ~ z + 1), 줄기 높이 trunkHeight, 위에 큰 잎 덩어리 (반지름 4).
	 * 줄기 둘레에 시메나와 (흰 새끼줄 고리와 늘어진 술), 밑동에 드러난 뿌리.
	 */
	static void sacredTree(MirrorBuilder m, int x, int h, int z, BlockState log, BlockState[] leaves, int trunkHeight) {
		int top = h + trunkHeight;
		double cx = x + 0.5;
		double cz = z + 0.5;
		for (int dy = -3; dy <= 3; dy++) {
			double r = dy < 2 ? 4.2 - Math.max(0, -dy - 1) * 0.6 : 3.2 - (dy - 2);
			for (int lx = (int) Math.floor(cx - r); lx <= Math.ceil(cx + r); lx++) {
				for (int lz = (int) Math.floor(cz - r); lz <= Math.ceil(cz + r); lz++) {
					double dxx = lx + 0.5 - cx;
					double dzz = lz + 0.5 - cz;
					if (lx > 0 || dxx * dxx + dzz * dzz > r * r) {
						continue;
					}
					m.setIfAir(lx, top + dy, lz, MirrorBuilder.pick(leaves, lx, top + dy, lz));
				}
			}
		}
		for (int tx = x; tx <= x + 1; tx++) {
			for (int tz = z; tz <= z + 1; tz++) {
				m.column(tx, tz, h + 1, top, log);
			}
		}
		// 시메나와: 줄기를 한 칸 바깥에서 두르는 흰 고리 (높이 h + 3), 앞뒤에 늘어진 술 (h + 2, 위쪽 반 블록)
		int ropeY = h + 3;
		for (int rx = x - 1; rx <= x + 2; rx++) {
			for (int rz = z - 1; rz <= z + 2; rz++) {
				boolean ring = rx == x - 1 || rx == x + 2 || rz == z - 1 || rz == z + 2;
				if (ring) {
					m.set(rx, ropeY, rz, ROPE);
				}
			}
		}
		m.set(x, ropeY - 1, z + 2, ROPE_TASSEL);
		m.set(x + 1, ropeY - 1, z - 1, ROPE_TASSEL);
		// 드러난 뿌리 (네 방향)
		BlockState rootX = log(logBlock(log), Direction.Axis.X);
		BlockState rootZ = log(logBlock(log), Direction.Axis.Z);
		m.set(x - 1, h + 1, z, rootX);
		m.set(x + 2, h + 1, z + 1, rootX);
		m.set(x + 1, h + 1, z - 1, rootZ);
		m.set(x, h + 1, z + 2, rootZ);
	}

	private static Block logBlock(BlockState log) {
		return log.getBlock();
	}

	/** 큰 방울 (천장에 매달림). */
	static BlockState bell(Direction facing) {
		return Blocks.BELL.defaultBlockState().setValue(BellBlock.ATTACHMENT, BellAttachType.CEILING)
				.setValue(BellBlock.FACING, facing);
	}
}

package com.touhoumod.map;

import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 좌우 대칭(x = 0 기준 거울) 맵을 짓는 도구. 맵 코드는 서쪽 절반(x &lt;= 0)만 적으면 동쪽(-x)에도 거울로 놓인다
 * (계단, 울타리처럼 방향이 있는 블록은 동서가 뒤집힌다). 높이 h는 1층 바닥 블록(y0) 기준.
 * 블록 고르기용 {@link #hash}는 |x|를 쓰므로 거울로 지어도 양쪽이 같은 무늬가 된다.
 */
final class MirrorBuilder {
	private final MapBuilder builder;
	private final int y0;

	MirrorBuilder(MapBuilder builder, int y0) {
		this.builder = builder;
		this.y0 = y0;
	}

	MapBuilder builder() {
		return builder;
	}

	int y0() {
		return y0;
	}

	/** (x, h, z)와 (-x, h, z)에 놓는다. x = 0이면 한 번만. */
	void set(int x, int h, int z, BlockState state) {
		builder.set(x, y0 + h, z, state);
		if (x != 0) {
			builder.set(-x, y0 + h, z, state.mirror(Mirror.FRONT_BACK));
		}
	}

	/** h1 ~ h2 (포함)를 같은 블록으로 채운다. */
	void column(int x, int z, int h1, int h2, BlockState state) {
		for (int h = h1; h <= h2; h++) {
			set(x, h, z, state);
		}
	}

	/** h1 ~ h2 (포함)를 팔레트에서 칸마다 골라 채운다. */
	void column(int x, int z, int h1, int h2, BlockState[] palette) {
		for (int h = h1; h <= h2; h++) {
			set(x, h, z, pick(palette, x, h, z));
		}
	}

	/** 비어 있는 칸에만 놓는다 (나뭇잎이 다른 구조물을 덮지 않게). 서쪽 칸 기준으로 보고 양쪽에 놓는다. */
	void setIfAir(int x, int h, int z, BlockState state) {
		if (builder.get(x, y0 + h, z).isAir()) {
			set(x, h, z, state);
		}
	}

	/** 문제 하나를 기록한다. */
	void problem(String message) {
		builder.problem(message);
	}

	/** 위치로 정해지는 의사 난수 (0 이상). |x|를 써서 좌우 대칭. */
	static int hash(int x, int y, int z) {
		int h = Math.abs(x) * 73856093 ^ y * 19349663 ^ z * 83492791;
		h ^= h >>> 13;
		h *= 0x5bd1e995;
		h ^= h >>> 15;
		return h & 0x7fffffff;
	}

	/** 팔레트에서 위치로 하나 고른다 (같은 블록을 여러 번 넣으면 그만큼 자주 나옴). */
	static BlockState pick(BlockState[] palette, int x, int y, int z) {
		return palette[hash(x, y, z) % palette.length];
	}
}

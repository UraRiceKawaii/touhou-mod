package com.touhoumod.ffa;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * 개인전 맵 범위: 두 꼭짓점을 대각선으로 하는 직사각형. 높이는 낮은 꼭짓점의 {@link #DEPTH_BELOW}블록 아래부터
 * 건축 높이 끝까지.
 *
 * @param dimension 차원
 * @param corner1   첫 번째 꼭짓점 (블록)
 * @param corner2   두 번째 꼭짓점 (블록)
 */
public record FfaArena(ResourceKey<Level> dimension, BlockPos corner1, BlockPos corner2) {
	/** 낮은 꼭짓점에서 아래로 범위에 넣는 블록 수. */
	public static final int DEPTH_BELOW = 10;

	public static final Codec<FfaArena> CODEC = RecordCodecBuilder.create(i -> i.group(
			Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(FfaArena::dimension),
			BlockPos.CODEC.fieldOf("corner1").forGetter(FfaArena::corner1),
			BlockPos.CODEC.fieldOf("corner2").forGetter(FfaArena::corner2)
	).apply(i, FfaArena::new));

	public int minX() {
		return Math.min(corner1.getX(), corner2.getX());
	}

	public int maxX() {
		return Math.max(corner1.getX(), corner2.getX());
	}

	public int minZ() {
		return Math.min(corner1.getZ(), corner2.getZ());
	}

	public int maxZ() {
		return Math.max(corner1.getZ(), corner2.getZ());
	}

	/** 범위 바닥 (블록 y, 포함). */
	public int floorY() {
		return Math.min(corner1.getY(), corner2.getY()) - DEPTH_BELOW;
	}

	/** 가로 (x) 블록 수. */
	public int width() {
		return maxX() - minX() + 1;
	}

	/** 세로 (z) 블록 수. */
	public int depth() {
		return maxZ() - minZ() + 1;
	}

	/** 블록이 범위 안인지 (차원은 따로 확인). */
	public boolean contains(BlockPos pos) {
		return pos.getX() >= minX() && pos.getX() <= maxX() && pos.getZ() >= minZ() && pos.getZ() <= maxZ()
				&& pos.getY() >= floorY();
	}

	/** 범위 가장자리까지의 가로 거리 (블록, 안쪽이면 0 이상). */
	public int edgeDistance(BlockPos pos) {
		return Math.min(Math.min(pos.getX() - minX(), maxX() - pos.getX()),
				Math.min(pos.getZ() - minZ(), maxZ() - pos.getZ()));
	}
}

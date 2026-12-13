package com.touhoumod.respawn;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 팀 부활 포인트 하나.
 *
 * @param dimension 차원
 * @param pos       부활 위치 (발 위치)
 * @param yaw       부활했을 때 바라보는 방향
 * @param floor     표시용 바닥을 깔기 전의 원래 블록 (삭제하거나 옮길 때 되돌린다)
 */
public record SpawnPoint(ResourceKey<Level> dimension, Vec3 pos, float yaw, List<FloorBlock> floor) {
	/** 바닥을 깔기 전의 원래 블록 하나. */
	public record FloorBlock(BlockPos pos, BlockState state) {
		static final Codec<FloorBlock> CODEC = RecordCodecBuilder.create(i -> i.group(
				BlockPos.CODEC.fieldOf("pos").forGetter(FloorBlock::pos),
				BlockState.CODEC.fieldOf("state").forGetter(FloorBlock::state)
		).apply(i, FloorBlock::new));
	}

	public static final Codec<SpawnPoint> CODEC = RecordCodecBuilder.create(i -> i.group(
			Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(SpawnPoint::dimension),
			Vec3.CODEC.fieldOf("pos").forGetter(SpawnPoint::pos),
			Codec.FLOAT.fieldOf("yaw").forGetter(SpawnPoint::yaw),
			FloorBlock.CODEC.listOf().optionalFieldOf("floor", List.of()).forGetter(SpawnPoint::floor)
	).apply(i, SpawnPoint::new));

	/** 바닥 없이 새 포인트 (설치할 때 {@link SpawnPoints}가 바닥을 깔고 채운다). */
	public SpawnPoint(ResourceKey<Level> dimension, Vec3 pos, float yaw) {
		this(dimension, pos, yaw, List.of());
	}

	/** 바닥 중심 블록 (발 바로 아래). */
	public BlockPos floorCenter() {
		return BlockPos.containing(pos).below();
	}
}

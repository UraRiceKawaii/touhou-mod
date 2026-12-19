package com.touhoumod.respawn;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 팀 부활 포인트 하나.
 *
 * @param dimension 차원
 * @param pos       부활 위치 (발 위치, 바닥 한가운데 블록 위)
 * @param yaw       부활했을 때 바라보는 방향. 발코니는 이 방향 쪽 한 면이 열려 있다
 * @param balcony   부활 구역(발코니: 높이 6 단상, 아래 채움)을 지었는지. false면 바닥만 깐 예전 방식
 * @param floor     설치 범위의 원래 블록 (바닥, 아래 채운 곳, 비운 공간. 삭제하거나 옮길 때 되돌린다)
 */
public record SpawnPoint(ResourceKey<Level> dimension, Vec3 pos, float yaw, boolean balcony, List<FloorBlock> floor) {
	/** 설치 전 원래 블록 하나. */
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
			Codec.BOOL.optionalFieldOf("balcony", false).forGetter(SpawnPoint::balcony),
			FloorBlock.CODEC.listOf().optionalFieldOf("floor", List.of()).forGetter(SpawnPoint::floor)
	).apply(i, SpawnPoint::new));

	/**
	 * 발코니 부활 포인트: base 블록(클릭한 블록, 명령어는 발밑 블록)보다 {@link RespawnConfig#BALCONY_FLOOR_HEIGHT}칸 위에
	 * 바닥을 깔고, 바닥 한가운데에 yaw 방향(가장 가까운 동서남북)을 바라보게 선다. 블록은 {@link SpawnPoints}가 짓는다.
	 */
	public static SpawnPoint balcony(ResourceKey<Level> dimension, BlockPos base, float yaw) {
		BlockPos floorCenter = base.above(RespawnConfig.BALCONY_FLOOR_HEIGHT);
		Vec3 pos = new Vec3(floorCenter.getX() + 0.5, floorCenter.getY() + 1.0, floorCenter.getZ() + 0.5);
		float facing = Direction.fromYRot(yaw).toYRot();
		return new SpawnPoint(dimension, pos, facing, true, List.of());
	}

	/**
	 * {@link #balcony(ResourceKey, BlockPos, float)}와 같지만 바라보는 방향을 동서남북으로 맞추지 않고 yaw 그대로 쓴다
	 * (맵이 대각선 방향을 정할 때. 예: 북동 = -135).
	 */
	public static SpawnPoint balconyFacingExactly(ResourceKey<Level> dimension, BlockPos base, float yaw) {
		BlockPos floorCenter = base.above(RespawnConfig.BALCONY_FLOOR_HEIGHT);
		Vec3 pos = new Vec3(floorCenter.getX() + 0.5, floorCenter.getY() + 1.0, floorCenter.getZ() + 0.5);
		return new SpawnPoint(dimension, pos, yaw, true, List.of());
	}

	/** 바닥 중심 블록 (발 바로 아래). */
	public BlockPos floorCenter() {
		return BlockPos.containing(pos).below();
	}

	/** 같은 위치, 방향에 원래 블록 목록만 바꾼 포인트. */
	SpawnPoint withFloor(List<FloorBlock> blocks) {
		return new SpawnPoint(dimension, pos, yaw, balcony, List.copyOf(blocks));
	}
}

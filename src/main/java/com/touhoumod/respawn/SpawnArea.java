package com.touhoumod.respawn;

import com.touhoumod.team.ZoneTeam;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 팀 부활 지역 하나: 수평 범위 [minX, maxX) × [minZ, maxZ), 높이 제한 없음.
 * 부활 포인트 바닥 표시와 같은 위치, 크기. 서버와 클라이언트가 같은 값을 쓴다 ({@link SpawnAreas}).
 */
public record SpawnArea(ZoneTeam team, ResourceKey<Level> dimension, double minX, double maxX, double minZ,
		double maxZ) {
	public static final StreamCodec<ByteBuf, SpawnArea> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.BYTE, area -> ZoneTeam.toByte(area.team()),
			ResourceKey.streamCodec(Registries.DIMENSION), SpawnArea::dimension,
			ByteBufCodecs.DOUBLE, SpawnArea::minX,
			ByteBufCodecs.DOUBLE, SpawnArea::maxX,
			ByteBufCodecs.DOUBLE, SpawnArea::minZ,
			ByteBufCodecs.DOUBLE, SpawnArea::maxZ,
			(team, dimension, minX, maxX, minZ, maxZ) ->
					new SpawnArea(ZoneTeam.fromByte(team), dimension, minX, maxX, minZ, maxZ));

	/** 부활 포인트 바닥 중심 블록을 가운데로 한 size×size 정사각형. */
	public static SpawnArea of(ZoneTeam team, SpawnPoint point, int size) {
		BlockPos center = point.floorCenter();
		int half = size / 2;
		return new SpawnArea(team, point.dimension(), center.getX() - half, center.getX() + half + 1,
				center.getZ() - half, center.getZ() + half + 1);
	}

	/** 상자가 경계를 넘어 들어와 있는지 (경계에 딱 붙어 있는 것은 아님). */
	public boolean overlaps(AABB box) {
		return box.maxX > minX && box.minX < maxX && box.maxZ > minZ && box.minZ < maxZ;
	}

	public boolean contains(Vec3 pos) {
		return pos.x >= minX && pos.x < maxX && pos.z >= minZ && pos.z < maxZ;
	}

	/** 한 변의 블록 수. */
	public int size() {
		return (int) Math.round(maxX - minX);
	}
}

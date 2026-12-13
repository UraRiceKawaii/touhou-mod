package com.touhoumod.respawn;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.touhoumod.TouhouMod;
import com.touhoumod.team.ZoneTeam;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.EnumMap;
import java.util.Map;

/** 월드에 저장되는 팀별 부활 포인트와 부활 지역 크기 (오버월드 데이터 폴더에 저장). */
final class SpawnPointData extends SavedData {
	private static final Codec<SpawnPointData> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.unboundedMap(ZoneTeam.CODEC, SpawnPoint.CODEC).fieldOf("points").forGetter(d -> d.points),
			Codec.INT.optionalFieldOf("size", RespawnConfig.DEFAULT_ZONE_SIZE).forGetter(d -> d.size)
	).apply(i, (points, size) -> {
		SpawnPointData data = new SpawnPointData();
		data.points.putAll(points);
		data.size = RespawnConfig.isValidZoneSize(size) ? size : RespawnConfig.DEFAULT_ZONE_SIZE;
		return data;
	}));

	static final SavedDataType<SpawnPointData> TYPE =
			new SavedDataType<>(TouhouMod.id("spawn_points"), SpawnPointData::new, CODEC,
					// 읽을 때 데이터 변환 종류를 반드시 넘겨야 한다 (null이면 오류). 버전이 같으면 아무것도 바꾸지 않는다.
					DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	final Map<ZoneTeam, SpawnPoint> points = new EnumMap<>(ZoneTeam.class);
	/** 부활 지역(= 바닥 표시) 정사각형 한 변의 블록 수 (홀수). */
	int size = RespawnConfig.DEFAULT_ZONE_SIZE;
}

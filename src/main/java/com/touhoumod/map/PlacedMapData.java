package com.touhoumod.map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.touhoumod.TouhouMod;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

/**
 * 월드에 지어 둔 맵 (한 번에 하나만, 오버월드 데이터 폴더에 저장). 맵이 바꾼 블록의 원래 상태를 기억해 두었다가,
 * 새 맵을 짓거나 맵을 지울 때 되돌린다.
 * 블록은 팔레트(서로 다른 상태 목록) + 위치 배열 + 상태 번호 배열로 저장해 크기를 줄인다.
 */
final class PlacedMapData extends SavedData {
	/** 지어 둔 맵 하나: 맵 번호, 차원, 바뀐 블록 위치와 원래 상태. */
	/** @param originX 맵 좌표 (0, 0)의 월드 x. 모르면 {@link #UNKNOWN} (위치를 저장하기 전에 지은 맵) */
	record PlacedMap(int mapId, ResourceKey<Level> dimension, int originX, int floorY, int originZ,
			List<BlockState> palette, long[] positions, int[] states) {
		static final int UNKNOWN = Integer.MIN_VALUE;

		static final Codec<PlacedMap> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("map").forGetter(PlacedMap::mapId),
				Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(PlacedMap::dimension),
				Codec.INT.optionalFieldOf("origin_x", UNKNOWN).forGetter(PlacedMap::originX),
				Codec.INT.optionalFieldOf("floor_y", UNKNOWN).forGetter(PlacedMap::floorY),
				Codec.INT.optionalFieldOf("origin_z", UNKNOWN).forGetter(PlacedMap::originZ),
				BlockState.CODEC.listOf().fieldOf("palette").forGetter(PlacedMap::palette),
				Codec.LONG_STREAM.fieldOf("positions").forGetter(m -> LongStream.of(m.positions())),
				Codec.INT_STREAM.fieldOf("states").forGetter(m -> IntStream.of(m.states()))
		).apply(i, (map, dimension, ox, fy, oz, palette, positions, states) ->
				new PlacedMap(map, dimension, ox, fy, oz, palette, positions.toArray(), states.toArray())));

		/** 원래 블록 목록(위치 → 상태)으로 만든다. */
		static PlacedMap of(int mapId, ResourceKey<Level> dimension, int originX, int floorY, int originZ,
				Map<Long, BlockState> originals) {
			List<BlockState> palette = new ArrayList<>();
			Map<BlockState, Integer> index = new HashMap<>();
			long[] positions = new long[originals.size()];
			int[] states = new int[originals.size()];
			int n = 0;
			for (Map.Entry<Long, BlockState> entry : originals.entrySet()) {
				positions[n] = entry.getKey();
				states[n] = index.computeIfAbsent(entry.getValue(), state -> {
					palette.add(state);
					return palette.size() - 1;
				});
				n++;
			}
			return new PlacedMap(mapId, dimension, originX, floorY, originZ, List.copyOf(palette), positions, states);
		}

		boolean knowsOrigin() {
			return originX != UNKNOWN && floorY != UNKNOWN && originZ != UNKNOWN;
		}

		int size() {
			return Math.min(positions.length, states.length);
		}

		BlockPos pos(int i) {
			return BlockPos.of(positions[i]);
		}

		BlockState state(int i) {
			return palette.get(states[i]);
		}
	}

	private static final Codec<PlacedMapData> CODEC = RecordCodecBuilder.create(i -> i.group(
			PlacedMap.CODEC.optionalFieldOf("placed").forGetter(d -> Optional.ofNullable(d.placed))
	).apply(i, placed -> {
		PlacedMapData data = new PlacedMapData();
		data.placed = placed.orElse(null);
		return data;
	}));

	static final SavedDataType<PlacedMapData> TYPE =
			new SavedDataType<>(TouhouMod.id("placed_map"), PlacedMapData::new, CODEC,
					DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	/** 레이싱 맵 ({@link RaceMaps}). 대전 맵과 따로 저장되어 함께 있을 수 있다. */
	static final SavedDataType<PlacedMapData> RACE_TYPE =
			new SavedDataType<>(TouhouMod.id("placed_race_map"), PlacedMapData::new, CODEC,
					DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	/** 지어 둔 맵. 없으면 null. */
	PlacedMap placed;
}

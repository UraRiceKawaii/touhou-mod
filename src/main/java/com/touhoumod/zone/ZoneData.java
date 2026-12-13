package com.touhoumod.zone;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.touhoumod.TouhouMod;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.List;

/** 월드에 저장되는 점령지 목록 (모든 차원을 한 파일에, 오버월드 데이터 폴더에 저장). */
final class ZoneData extends SavedData {
	private static final Codec<ZoneData> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("next_id").forGetter(d -> d.nextId),
			CaptureZone.CODEC.listOf().fieldOf("zones").forGetter(d -> d.zones)
	).apply(i, (nextId, zones) -> {
		ZoneData data = new ZoneData();
		data.nextId = nextId;
		data.zones.addAll(zones);
		return data;
	}));

	static final SavedDataType<ZoneData> TYPE =
			new SavedDataType<>(TouhouMod.id("capture_zones"), ZoneData::new, CODEC,
					// 읽을 때 데이터 변환 종류를 반드시 넘겨야 한다 (null이면 오류). 버전이 같으면 아무것도 바꾸지 않는다.
					DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	final List<CaptureZone> zones = new ArrayList<>();
	private int nextId = 1;

	int takeId() {
		setDirty();
		return nextId++;
	}
}

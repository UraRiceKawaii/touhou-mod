package com.touhoumod.ffa;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.touhoumod.TouhouMod;
import net.minecraft.core.GlobalPos;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 월드에 저장되는 개인전 배치 (오버월드 데이터 폴더): 범위 꼭짓점, 거점과 부활 지점, 검토 중인지,
 * 이름 붙여 저장한 배치 ({@code /touhou ffa save|load}). 저장한 배치는 생성으로 거점이 지워져도 그대로 남는다.
 */
final class FfaArenaData extends SavedData {
	/** 이름 붙여 저장한 배치. */
	record Layout(Optional<GlobalPos> pos1, Optional<GlobalPos> pos2, List<FfaPoint> points) {
		static final Codec<Layout> CODEC = RecordCodecBuilder.create(i -> i.group(
				GlobalPos.CODEC.optionalFieldOf("pos1").forGetter(Layout::pos1),
				GlobalPos.CODEC.optionalFieldOf("pos2").forGetter(Layout::pos2),
				FfaPoint.CODEC.listOf().fieldOf("points").forGetter(Layout::points)
		).apply(i, Layout::new));
	}

	private static final Codec<FfaArenaData> CODEC = RecordCodecBuilder.create(i -> i.group(
			GlobalPos.CODEC.optionalFieldOf("pos1").forGetter(d -> Optional.ofNullable(d.pos1)),
			GlobalPos.CODEC.optionalFieldOf("pos2").forGetter(d -> Optional.ofNullable(d.pos2)),
			FfaPoint.CODEC.listOf().optionalFieldOf("points", List.of()).forGetter(d -> List.copyOf(d.points)),
			Codec.BOOL.optionalFieldOf("review", false).forGetter(d -> d.review),
			Codec.unboundedMap(Codec.STRING, Layout.CODEC).optionalFieldOf("layouts", Map.of())
					.forGetter(d -> Map.copyOf(d.layouts))
	).apply(i, (pos1, pos2, points, review, layouts) -> {
		FfaArenaData data = new FfaArenaData();
		data.pos1 = pos1.orElse(null);
		data.pos2 = pos2.orElse(null);
		data.points.addAll(points);
		data.review = review;
		data.layouts.putAll(layouts);
		return data;
	}));

	static final SavedDataType<FfaArenaData> TYPE =
			new SavedDataType<>(TouhouMod.id("ffa_arena"), FfaArenaData::new, CODEC,
					// 읽을 때 데이터 변환 종류를 반드시 넘겨야 한다 (null이면 오류). 버전이 같으면 아무것도 바꾸지 않는다.
					DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	GlobalPos pos1;
	GlobalPos pos2;
	/** 거점, 부활 지점 (종류마다 들어간 순서가 번호 순서). */
	final List<FfaPoint> points = new ArrayList<>();
	/** 생성이 끝나 관리자 검토 중인지 (승인 전에는 시작할 수 없다). */
	boolean review;
	final Map<String, Layout> layouts = new LinkedHashMap<>();
}

package com.touhoumod.match;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.touhoumod.TouhouMod;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 월드에 저장되는 게임 방식과 개인전 참가자 (오버월드 데이터 폴더). */
final class MatchModeData extends SavedData {
	private static final Codec<MatchModeData> CODEC = RecordCodecBuilder.create(i -> i.group(
			MatchMode.CODEC.optionalFieldOf("mode", MatchMode.TEAM).forGetter(d -> d.mode),
			UUIDUtil.STRING_CODEC.listOf().optionalFieldOf("participants", List.of())
					.forGetter(d -> new ArrayList<>(d.participants))
	).apply(i, (mode, participants) -> {
		MatchModeData data = new MatchModeData();
		data.mode = mode;
		data.participants.addAll(participants);
		return data;
	}));

	static final SavedDataType<MatchModeData> TYPE =
			new SavedDataType<>(TouhouMod.id("match_mode"), MatchModeData::new, CODEC,
					// 읽을 때 데이터 변환 종류를 반드시 넘겨야 한다 (null이면 오류). 버전이 같으면 아무것도 바꾸지 않는다.
					DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	MatchMode mode = MatchMode.TEAM;
	final Set<UUID> participants = new LinkedHashSet<>();

	ModeState state() {
		return new ModeState(mode, participants);
	}
}

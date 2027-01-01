package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 서버 → 레이싱 참가자: 경기 결과 (순위 순서). */
public record RaceResultPayload(List<Row> rows) implements CustomPacketPayload {
	public static final Type<RaceResultPayload> TYPE = new Type<>(TouhouMod.id("race_result"));
	public static final StreamCodec<RegistryFriendlyByteBuf, RaceResultPayload> CODEC =
			StreamCodec.ofMember(RaceResultPayload::write, RaceResultPayload::read);

	/**
	 * @param time     완주 시간 (밀리초), 미완주면 -1
	 * @param bestLap  이번 경기에서 가장 빠른 랩 (밀리초), 한 바퀴도 못 돌았으면 -1
	 * @param bestTime 완주 시간이 개인 최고 기록인지
	 */
	public record Row(UUID id, String name, int time, int bestLap, boolean bestTime) {
	}

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(rows.size());
		for (Row r : rows) {
			UUIDUtil.STREAM_CODEC.encode(buf, r.id);
			buf.writeUtf(r.name);
			buf.writeVarInt(r.time);
			buf.writeVarInt(r.bestLap);
			buf.writeBoolean(r.bestTime);
		}
	}

	private static RaceResultPayload read(RegistryFriendlyByteBuf buf) {
		int n = buf.readVarInt();
		List<Row> rows = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			rows.add(new Row(UUIDUtil.STREAM_CODEC.decode(buf), buf.readUtf(), buf.readVarInt(), buf.readVarInt(),
					buf.readBoolean()));
		}
		return new RaceResultPayload(List.copyOf(rows));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

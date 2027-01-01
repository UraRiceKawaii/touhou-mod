package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 서버 → 레이싱 참가자: 경기 상황. 경기가 끝나거나 빠지면 {@link #NONE}을 보낸다.
 *
 * @param phase       진행 단계
 * @param ticks       COUNTDOWN: GO까지 남은 틱, RUNNING: GO부터 지난 틱
 * @param endingTicks 1등이 완주한 뒤 끝날 때까지 남은 틱 (아직이면 -1)
 * @param lapStart    내 지금 바퀴가 시작된 시각 (GO부터, 밀리초)
 * @param wrongWay    내가 거꾸로 가는 중인지
 * @param originX     트랙 좌표 (0, 0, 0)이 놓인 월드 위치. y = 가장 낮은 길바닥의 윗면
 * @param rows        모든 참가자, 순위 순서
 */
public record RaceStatePayload(Phase phase, int ticks, int endingTicks, int lapStart, boolean wrongWay, int originX,
		int originY, int originZ, List<Row> rows) implements CustomPacketPayload {
	public static final Type<RaceStatePayload> TYPE = new Type<>(TouhouMod.id("race_state"));
	public static final StreamCodec<RegistryFriendlyByteBuf, RaceStatePayload> CODEC =
			StreamCodec.ofMember(RaceStatePayload::write, RaceStatePayload::read);
	public static final RaceStatePayload NONE = new RaceStatePayload(Phase.NONE, 0, -1, 0, false, 0, 0, 0, List.of());

	public enum Phase {
		NONE, COUNTDOWN, RUNNING
	}

	/**
	 * @param lap  지금 달리는 바퀴 (1부터)
	 * @param time 완주 시간 (밀리초), 아직이면 -1
	 * @param gone 경기에서 빠졌는지
	 * @param at   출발선에서 길을 따라 나아간 거리 (미니맵: 멀어서 보이지 않는 사람의 위치)
	 */
	public record Row(UUID id, String name, int lap, int time, boolean gone, float at) {
	}

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeEnum(phase);
		buf.writeVarInt(ticks);
		buf.writeVarInt(endingTicks);
		buf.writeVarInt(lapStart);
		buf.writeBoolean(wrongWay);
		buf.writeInt(originX);
		buf.writeInt(originY);
		buf.writeInt(originZ);
		buf.writeVarInt(rows.size());
		for (Row r : rows) {
			UUIDUtil.STREAM_CODEC.encode(buf, r.id);
			buf.writeUtf(r.name);
			buf.writeVarInt(r.lap);
			buf.writeVarInt(r.time);
			buf.writeBoolean(r.gone);
			buf.writeFloat(r.at);
		}
	}

	private static RaceStatePayload read(RegistryFriendlyByteBuf buf) {
		Phase phase = buf.readEnum(Phase.class);
		int ticks = buf.readVarInt();
		int ending = buf.readVarInt();
		int lapStart = buf.readVarInt();
		boolean wrongWay = buf.readBoolean();
		int x = buf.readInt();
		int y = buf.readInt();
		int z = buf.readInt();
		int n = buf.readVarInt();
		List<Row> rows = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			rows.add(new Row(UUIDUtil.STREAM_CODEC.decode(buf), buf.readUtf(), buf.readVarInt(), buf.readVarInt(),
					buf.readBoolean(), buf.readFloat()));
		}
		return new RaceStatePayload(phase, ticks, ending, lapStart, wrongWay, x, y, z, List.copyOf(rows));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

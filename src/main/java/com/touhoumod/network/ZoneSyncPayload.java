package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * 서버 → 클라이언트: 이 차원의 점령지 상태 전체 (게이지, 소유 표시를 그리는 데 쓴다).
 * 상태가 바뀔 때, 점령 시도 중에는 일정 간격으로, 접속 / 차원 이동 / 리스폰 때 보낸다.
 * 사이 프레임은 클라이언트가 progress + rate x 지난 틱으로 이어서 그린다.
 */
public record ZoneSyncPayload(List<Entry> zones) implements CustomPacketPayload {
	/**
	 * 점령지 하나.
	 *
	 * @param id        점령지 번호
	 * @param center    바닥 중심 블록
	 * @param name      이름 (A, B, C ...)
	 * @param owner     소유 팀 (0 없음, 1 블루, 2 레드)
	 * @param capturing 점령 시도 중인 팀 (0이면 시도 없음)
	 * @param progress  점령 진행률 (0~1)
	 * @param rate      틱당 진행률 증가량
	 * @param rings     소유 팀 색으로 바뀐 바닥 겹 수
	 * @param maxRings  바닥 전체 겹 수 (반지름 + 1. 점령지 종류마다 다르다)
	 */
	public record Entry(int id, BlockPos center, String name, byte owner, byte capturing, float progress, float rate,
			byte rings, byte maxRings) {
		public static final StreamCodec<ByteBuf, Entry> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, Entry::id,
				BlockPos.STREAM_CODEC, Entry::center,
				ByteBufCodecs.STRING_UTF8, Entry::name,
				ByteBufCodecs.BYTE, Entry::owner,
				ByteBufCodecs.BYTE, Entry::capturing,
				ByteBufCodecs.FLOAT, Entry::progress,
				ByteBufCodecs.FLOAT, Entry::rate,
				ByteBufCodecs.BYTE, Entry::rings,
				ByteBufCodecs.BYTE, Entry::maxRings,
				Entry::new);
	}

	public static final Type<ZoneSyncPayload> TYPE = new Type<>(TouhouMod.id("zone_sync"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ZoneSyncPayload> CODEC = StreamCodec.composite(
			Entry.CODEC.apply(ByteBufCodecs.list()), ZoneSyncPayload::zones, ZoneSyncPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

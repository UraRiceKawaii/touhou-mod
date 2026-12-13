package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;
import java.util.UUID;

/**
 * 서버 → 클라이언트: 접속한 모든 플레이어의 레벨, 캐릭터, 궁극기 상태 (탭 플레이어 목록용).
 * 바뀌었을 때 일정 간격으로, 접속 때 보낸다. 우리 팀과 상대 팀 모두 들어 있다.
 */
public record PlayerStatusPayload(List<Entry> players) implements CustomPacketPayload {
	/**
	 * @param id         플레이어 UUID
	 * @param level      레벨
	 * @param character  캐릭터 id (없으면 빈 문자열)
	 * @param ultPercent 궁극기 게이지 % (0~100, 궁극기가 없으면 -1)
	 * @param ultReady   궁극기를 지금 쓸 수 있는지
	 */
	public record Entry(UUID id, int level, String character, int ultPercent, boolean ultReady) {
		public static final StreamCodec<ByteBuf, Entry> CODEC = StreamCodec.composite(
				UUIDUtil.STREAM_CODEC, Entry::id,
				ByteBufCodecs.VAR_INT, Entry::level,
				ByteBufCodecs.STRING_UTF8, Entry::character,
				ByteBufCodecs.INT, Entry::ultPercent,
				ByteBufCodecs.BOOL, Entry::ultReady,
				Entry::new);
	}

	public static final Type<PlayerStatusPayload> TYPE = new Type<>(TouhouMod.id("player_status"));
	public static final StreamCodec<RegistryFriendlyByteBuf, PlayerStatusPayload> CODEC = StreamCodec.composite(
			Entry.CODEC.apply(ByteBufCodecs.list()), PlayerStatusPayload::players, PlayerStatusPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

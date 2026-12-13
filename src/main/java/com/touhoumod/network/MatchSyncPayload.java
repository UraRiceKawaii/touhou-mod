package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 서버 → 클라이언트: 게임 진행 상태 (현황판 시간 표시용).
 * 시작, 끝, 접속 때와 진행 중 일정 간격으로 보낸다. 사이에는 클라이언트가 이어서 센다.
 *
 * @param running        게임 중인지
 * @param remainingTicks 남은 시간 (틱)
 */
public record MatchSyncPayload(boolean running, int remainingTicks) implements CustomPacketPayload {
	public static final Type<MatchSyncPayload> TYPE = new Type<>(TouhouMod.id("match_sync"));
	public static final StreamCodec<RegistryFriendlyByteBuf, MatchSyncPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.BOOL, MatchSyncPayload::running,
			ByteBufCodecs.VAR_INT, MatchSyncPayload::remainingTicks,
			MatchSyncPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

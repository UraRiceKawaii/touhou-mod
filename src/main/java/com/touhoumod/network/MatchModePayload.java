package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import com.touhoumod.match.MatchMode;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;
import java.util.UUID;

/**
 * 서버 → 클라이언트: 게임 방식과 개인전 참가자. 클라이언트도 같은 적, 아군 판정({@code team.Relations})을 쓰게 한다.
 * 접속할 때, 바뀔 때 보낸다.
 */
public record MatchModePayload(MatchMode mode, List<UUID> participants) implements CustomPacketPayload {
	public static final Type<MatchModePayload> TYPE = new Type<>(TouhouMod.id("match_mode"));
	public static final StreamCodec<RegistryFriendlyByteBuf, MatchModePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.BOOL.map(ffa -> ffa ? MatchMode.FFA : MatchMode.TEAM, mode -> mode == MatchMode.FFA),
			MatchModePayload::mode,
			UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list()), MatchModePayload::participants,
			MatchModePayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * 서버 → 모든 클라이언트: 지금 부활 보호가 있는 플레이어의 엔티티 id 목록 (몸 주변을 도는 부활 아이콘용).
 * 상대 팀 플레이어 것도 보낸다 (아이콘은 모두에게 보이는 표시). 바뀌었을 때만 보낸다.
 */
public record ReviveGuardHoldersPayload(List<Integer> entityIds) implements CustomPacketPayload {
	public static final Type<ReviveGuardHoldersPayload> TYPE = new Type<>(TouhouMod.id("revive_guard_holders"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ReviveGuardHoldersPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), ReviveGuardHoldersPayload::entityIds,
			ReviveGuardHoldersPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

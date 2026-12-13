package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 서버 → 클라이언트: 진행 중이던 렌더링 이펙트를 바로 지운다 (시전 중 시전자가 죽거나 나감 등). */
public record FxCancelPayload(int castId) implements CustomPacketPayload {
	public static final Type<FxCancelPayload> TYPE = new Type<>(TouhouMod.id("fx_cancel"));
	public static final StreamCodec<RegistryFriendlyByteBuf, FxCancelPayload> CODEC =
			StreamCodec.composite(ByteBufCodecs.VAR_INT, FxCancelPayload::castId, FxCancelPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

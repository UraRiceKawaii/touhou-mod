package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 클라이언트 → 서버: 화면 복구 키를 눌렀으니 진짜 상태를 다시 보내 달라. 답은 {@link ViewSyncPayload}. */
public record ViewSyncRequestPayload() implements CustomPacketPayload {
	public static final Type<ViewSyncRequestPayload> TYPE = new Type<>(TouhouMod.id("view_sync_request"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ViewSyncRequestPayload> CODEC =
			StreamCodec.unit(new ViewSyncRequestPayload());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

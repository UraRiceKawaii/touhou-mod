package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 클라이언트 → 서버: 좌클릭으로 왼손 보조권총을 한 발 쏜다 (누를 때마다 하나). 쏠 수 있는지는 서버가 정한다. */
public record SidearmFirePayload() implements CustomPacketPayload {
	public static final Type<SidearmFirePayload> TYPE = new Type<>(TouhouMod.id("sidearm_fire"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SidearmFirePayload> CODEC =
			StreamCodec.unit(new SidearmFirePayload());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

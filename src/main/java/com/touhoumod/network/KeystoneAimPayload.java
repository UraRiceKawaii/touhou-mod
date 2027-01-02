package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 서버 → 요석을 충전하는 텐시 하나: 위치 표시를 시작하거나 지운다. 위치는 클라이언트가 매 프레임 계산하고, 떼는 순간 마지막으로 그린
 * 조준을 {@link KeystoneReleasePayload}로 돌려준다.
 *
 * @param castId 이번 충전 번호. {@link #HIDE}면 표시를 지운다
 */
public record KeystoneAimPayload(int castId) implements CustomPacketPayload {
	public static final int HIDE = 0;
	public static final Type<KeystoneAimPayload> TYPE = new Type<>(TouhouMod.id("keystone_aim"));
	public static final StreamCodec<RegistryFriendlyByteBuf, KeystoneAimPayload> CODEC =
			StreamCodec.ofMember(KeystoneAimPayload::write, KeystoneAimPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
	}

	private static KeystoneAimPayload read(RegistryFriendlyByteBuf buf) {
		return new KeystoneAimPayload(buf.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import com.touhoumod.skill.tenshi.KeystoneTuning;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 서버 → 요석을 충전하는 텐시 하나: 위치 표시를 시작하거나 지운다. 위치는 클라이언트가 매 프레임 계산하고, 떼는 순간 마지막으로 그린
 * 조준을 {@link KeystoneReleasePayload}로 돌려준다.
 *
 * @param castId 이번 충전 번호. {@link #HIDE}면 표시를 지운다
 * @param tuning 이번 충전이 쓰는 충전 시간과 사거리 (충전 도중에 수치를 다시 불러와도 바뀌지 않는다)
 */
public record KeystoneAimPayload(int castId, KeystoneTuning tuning) implements CustomPacketPayload {
	public static final int HIDE = 0;
	public static final Type<KeystoneAimPayload> TYPE = new Type<>(TouhouMod.id("keystone_aim"));
	public static final StreamCodec<RegistryFriendlyByteBuf, KeystoneAimPayload> CODEC =
			StreamCodec.ofMember(KeystoneAimPayload::write, KeystoneAimPayload::read);

	/** 표시를 지운다. */
	public static KeystoneAimPayload hide() {
		return new KeystoneAimPayload(HIDE, KeystoneTuning.current());
	}

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		buf.writeDouble(tuning.chargeSeconds());
		buf.writeDouble(tuning.minRange());
		buf.writeDouble(tuning.maxRange());
	}

	private static KeystoneAimPayload read(RegistryFriendlyByteBuf buf) {
		return new KeystoneAimPayload(buf.readVarInt(),
				new KeystoneTuning(buf.readDouble(), buf.readDouble(), buf.readDouble()));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 서버 → 총 주인 클라이언트: 탄창 상태 (화면 오른쪽 아래 탄 수 표시, 1인칭 장전 모션). 바뀌었을 때만 보낸다.
 *
 * @param offhand        왼손 권총의 상태인지 (주 무기와 따로 표시)
 * @param visible        표시할지 (총을 가지고 있을 때만)
 * @param ammo           남은 탄
 * @param capacity       탄창 크기 (발포 중독증 중에는 100)
 * @param reloading      장전 중인지
 * @param reloadProgress 장전 진행 (0~1)
 */
public record GunStatePayload(boolean offhand, boolean visible, int ammo, int capacity, boolean reloading,
		float reloadProgress) implements CustomPacketPayload {
	public static GunStatePayload hidden(boolean offhand) {
		return new GunStatePayload(offhand, false, 0, 0, false, 0f);
	}

	public static final Type<GunStatePayload> TYPE = new Type<>(TouhouMod.id("gun_state"));
	public static final StreamCodec<RegistryFriendlyByteBuf, GunStatePayload> CODEC =
			StreamCodec.ofMember(GunStatePayload::write, GunStatePayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeBoolean(offhand);
		buf.writeBoolean(visible);
		buf.writeVarInt(ammo);
		buf.writeVarInt(capacity);
		buf.writeBoolean(reloading);
		buf.writeFloat(reloadProgress);
	}

	private static GunStatePayload read(RegistryFriendlyByteBuf buf) {
		return new GunStatePayload(buf.readBoolean(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(),
				buf.readBoolean(), buf.readFloat());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

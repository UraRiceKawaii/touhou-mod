package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 서버 → 쏜 사람 클라이언트: 내 총알이 적에게 맞았다 (조준점 적중 표시).
 *
 * @param kill 그 한 발로 처치했는지
 */
public record GunHitPayload(boolean kill) implements CustomPacketPayload {
	public static final Type<GunHitPayload> TYPE = new Type<>(TouhouMod.id("gun_hit"));
	public static final StreamCodec<RegistryFriendlyByteBuf, GunHitPayload> CODEC =
			StreamCodec.ofMember(GunHitPayload::write, GunHitPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeBoolean(kill);
	}

	private static GunHitPayload read(RegistryFriendlyByteBuf buf) {
		return new GunHitPayload(buf.readBoolean());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

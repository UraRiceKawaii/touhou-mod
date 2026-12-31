package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import com.touhoumod.skill.shield.ShieldPlane;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 서버 → 클라이언트: 투사체를 막는 방패를 세웠다. 사라질 때는 {@link FxCancelPayload}.
 *
 * @param castId  이펙트 번호
 * @param ownerId 세운 사람 엔티티 id
 * @param plane   방패 위치와 크기 (클라이언트 총알 궤적도 여기서 멈춘다). 위치는 세운 사람을 따라 움직인다
 * @param distance 세운 사람 앞 거리 (블록)
 * @param ticks   남은 시간 (틱)
 */
public record ShieldWallPayload(int castId, int ownerId, ShieldPlane plane, double distance, int ticks)
		implements CustomPacketPayload {
	public static final Type<ShieldWallPayload> TYPE = new Type<>(TouhouMod.id("shield_wall"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ShieldWallPayload> CODEC =
			StreamCodec.ofMember(ShieldWallPayload::write, ShieldWallPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		buf.writeVarInt(ownerId);
		plane.write(buf);
		buf.writeDouble(distance);
		buf.writeVarInt(ticks);
	}

	private static ShieldWallPayload read(RegistryFriendlyByteBuf buf) {
		return new ShieldWallPayload(buf.readVarInt(), buf.readVarInt(), ShieldPlane.read(buf), buf.readDouble(),
				buf.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

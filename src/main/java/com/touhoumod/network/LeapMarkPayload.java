package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * 서버 → 클라이언트: 도약 공격(집중 돌파)이 떨어질 자리. 준비를 시작할 때 모두에게 보내고, 착륙까지 바닥에 표시한다.
 *
 * @param castId   이펙트 번호 (취소는 {@link FxCancelPayload})
 * @param casterId 시전자 엔티티 id
 * @param landing  도착 지점 (발 위치)
 * @param radius   범위 반지름 (블록)
 * @param ticks    착륙까지 (틱)
 */
public record LeapMarkPayload(int castId, int casterId, Vec3 landing, float radius, int ticks)
		implements CustomPacketPayload {
	public static final Type<LeapMarkPayload> TYPE = new Type<>(TouhouMod.id("leap_mark"));
	public static final StreamCodec<RegistryFriendlyByteBuf, LeapMarkPayload> CODEC =
			StreamCodec.ofMember(LeapMarkPayload::write, LeapMarkPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		buf.writeVarInt(casterId);
		Vec3.STREAM_CODEC.encode(buf, landing);
		buf.writeFloat(radius);
		buf.writeVarInt(ticks);
	}

	private static LeapMarkPayload read(RegistryFriendlyByteBuf buf) {
		return new LeapMarkPayload(buf.readVarInt(), buf.readVarInt(), Vec3.STREAM_CODEC.decode(buf), buf.readFloat(),
				buf.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

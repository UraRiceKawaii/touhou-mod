package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * 서버 → 클라이언트: 집중 돌파 착륙 표시의 지금 위치 (움직이는 동안 매 틱).
 *
 * @param castId   이펙트 번호
 * @param sequence 여기까지 반영한 시전자의 입력 번호 ({@link BreakthroughInputPayload}). 시전자만 쓴다
 * @param position 위치 (발)
 */
public record BreakthroughMovePayload(int castId, int sequence, Vec3 position) implements CustomPacketPayload {
	public static final Type<BreakthroughMovePayload> TYPE = new Type<>(TouhouMod.id("breakthrough_move"));
	public static final StreamCodec<RegistryFriendlyByteBuf, BreakthroughMovePayload> CODEC =
			StreamCodec.ofMember(BreakthroughMovePayload::write, BreakthroughMovePayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		buf.writeVarInt(sequence);
		Vec3.STREAM_CODEC.encode(buf, position);
	}

	private static BreakthroughMovePayload read(RegistryFriendlyByteBuf buf) {
		return new BreakthroughMovePayload(buf.readVarInt(), buf.readVarInt(), Vec3.STREAM_CODEC.decode(buf));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

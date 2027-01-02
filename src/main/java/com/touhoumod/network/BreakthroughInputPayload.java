package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 클라이언트 → 서버: 집중 돌파 표시를 한 틱 움직이는 입력. 위치는 서버가 계산한다.
 *
 * @param castId   이펙트 번호
 * @param sequence 입력 번호 (1부터)
 * @param keys     누른 방향 키 ({@code BreakthroughPath})
 * @param yaw      화면 방향 (도)
 * @param fix      이 입력까지 움직이고 표시를 고정한다 (우클릭)
 */
public record BreakthroughInputPayload(int castId, int sequence, int keys, float yaw, boolean fix)
		implements CustomPacketPayload {
	public static final Type<BreakthroughInputPayload> TYPE = new Type<>(TouhouMod.id("breakthrough_input"));
	public static final StreamCodec<RegistryFriendlyByteBuf, BreakthroughInputPayload> CODEC =
			StreamCodec.ofMember(BreakthroughInputPayload::write, BreakthroughInputPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		buf.writeVarInt(sequence);
		buf.writeByte(keys);
		buf.writeFloat(yaw);
		buf.writeBoolean(fix);
	}

	private static BreakthroughInputPayload read(RegistryFriendlyByteBuf buf) {
		return new BreakthroughInputPayload(buf.readVarInt(), buf.readVarInt(), buf.readByte(), buf.readFloat(),
				buf.readBoolean());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

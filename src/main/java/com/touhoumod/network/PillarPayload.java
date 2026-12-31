package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * 서버 → 클라이언트: 돌기둥(텐시 "요석")이 솟았다. 클라이언트는 그림과 이동 충돌에 같이 쓴다. 일찍 없앨 때는 {@link FxCancelPayload}.
 *
 * @param base     바닥 가운데
 * @param diameter 지름, height 높이 (블록)
 * @param ticks    서 있는 시간 (틱)
 */
public record PillarPayload(int castId, Vec3 base, double diameter, double height, int ticks)
		implements CustomPacketPayload {
	public static final Type<PillarPayload> TYPE = new Type<>(TouhouMod.id("pillar"));
	public static final StreamCodec<RegistryFriendlyByteBuf, PillarPayload> CODEC =
			StreamCodec.ofMember(PillarPayload::write, PillarPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		Vec3.STREAM_CODEC.encode(buf, base);
		buf.writeDouble(diameter);
		buf.writeDouble(height);
		buf.writeVarInt(ticks);
	}

	private static PillarPayload read(RegistryFriendlyByteBuf buf) {
		return new PillarPayload(buf.readVarInt(), Vec3.STREAM_CODEC.decode(buf), buf.readDouble(), buf.readDouble(),
				buf.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * 서버 → 클라이언트: 밧줄 이펙트 ({@link com.touhoumod.skill.fx.RopeVisual}) 상태가 바뀜. 같은 castId로 여러 번 보낸다.
 * <ul>
 *   <li>{@link #LAUNCH}: 던짐. 클라이언트는 origin에서 direction으로 틱당 stepPerTick 블록씩 range까지 끝을 날린다.</li>
 *   <li>{@link #ATTACH}: targetId 대상에게 맞음. 끝이 대상에 붙고 눈이 떠진다.</li>
 *   <li>{@link #END}: 끝남 (벽, 사거리 끝, 끌어당기기 끝). 밧줄이 잠깐 흐려지며 사라진다.</li>
 * </ul>
 */
public record RopeFxPayload(int castId, int state, int casterId, int targetId, Identifier visual, Vec3 origin,
		Vec3 direction, float stepPerTick, float range) implements CustomPacketPayload {
	public static final int LAUNCH = 0;
	public static final int ATTACH = 1;
	public static final int END = 2;

	public static final Type<RopeFxPayload> TYPE = new Type<>(TouhouMod.id("rope_fx"));
	public static final StreamCodec<RegistryFriendlyByteBuf, RopeFxPayload> CODEC =
			StreamCodec.ofMember(RopeFxPayload::write, RopeFxPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		buf.writeVarInt(state);
		buf.writeVarInt(casterId);
		buf.writeVarInt(targetId);
		Identifier.STREAM_CODEC.encode(buf, visual);
		Vec3.STREAM_CODEC.encode(buf, origin);
		Vec3.STREAM_CODEC.encode(buf, direction);
		buf.writeFloat(stepPerTick);
		buf.writeFloat(range);
	}

	private static RopeFxPayload read(RegistryFriendlyByteBuf buf) {
		return new RopeFxPayload(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
				Identifier.STREAM_CODEC.decode(buf), Vec3.STREAM_CODEC.decode(buf), Vec3.STREAM_CODEC.decode(buf),
				buf.readFloat(), buf.readFloat());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

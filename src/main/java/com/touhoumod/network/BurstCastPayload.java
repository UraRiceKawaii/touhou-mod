package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * 서버 → 클라이언트: 크게 퍼지는 빛 이펙트 시작 ({@link com.touhoumod.skill.fx.BurstVisual}).
 * 클라이언트는 받은 순간부터 feet 위치에 그린다. 판정은 없다 (보이기만 함).
 *
 * @param castId   시전 번호
 * @param casterId 시전자 엔티티 id (시전자 화면에서는 반투명하게 그린다)
 * @param visual   모습 설정 id
 * @param feet     시전자 발 위치
 * @param height   시전자 키 (빛 덩어리 높이)
 */
public record BurstCastPayload(int castId, int casterId, Identifier visual, Vec3 feet, float height)
		implements CustomPacketPayload {
	public static final Type<BurstCastPayload> TYPE = new Type<>(TouhouMod.id("burst_cast"));
	public static final StreamCodec<RegistryFriendlyByteBuf, BurstCastPayload> CODEC =
			StreamCodec.ofMember(BurstCastPayload::write, BurstCastPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		buf.writeVarInt(casterId);
		Identifier.STREAM_CODEC.encode(buf, visual);
		Vec3.STREAM_CODEC.encode(buf, feet);
		buf.writeFloat(height);
	}

	private static BurstCastPayload read(RegistryFriendlyByteBuf buf) {
		return new BurstCastPayload(buf.readVarInt(), buf.readVarInt(), Identifier.STREAM_CODEC.decode(buf),
				Vec3.STREAM_CODEC.decode(buf), buf.readFloat());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

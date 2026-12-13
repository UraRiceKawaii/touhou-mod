package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * 서버 → 클라이언트: 빔 스킬 시전 시작. 클라이언트는 받은 순간부터 마법진을 그리고,
 * chargeTicks 뒤에 빔을 visibleTicks 동안 그린다. 판정과 데미지는 서버가 따로 한다.
 *
 * @param castId       시전 번호 (취소할 때 같은 번호로 {@link FxCancelPayload}를 보낸다)
 * @param casterId     시전자 엔티티 id (시전자 화면에서는 빔을 반투명하게 그린다)
 * @param visual       모습 설정 id ({@link com.touhoumod.skill.fx.BeamVisual})
 * @param start        마법진 중심 = 빔 시작면 중심 (모습 기준. 판정 시작점과 다를 수 있다)
 * @param direction    빔 방향 (단위 벡터)
 * @param radius       빔 반경 (블록)
 * @param length       빔 길이 (블록, 모습 기준)
 * @param chargeTicks  시전(충전) 시간 (틱)
 * @param visibleTicks 빔이 보이는 시간 (틱)
 */
public record BeamCastPayload(int castId, int casterId, Identifier visual, Vec3 start, Vec3 direction, float radius,
		float length, int chargeTicks, int visibleTicks) implements CustomPacketPayload {
	public static final Type<BeamCastPayload> TYPE = new Type<>(TouhouMod.id("beam_cast"));
	public static final StreamCodec<RegistryFriendlyByteBuf, BeamCastPayload> CODEC =
			StreamCodec.ofMember(BeamCastPayload::write, BeamCastPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		buf.writeVarInt(casterId);
		Identifier.STREAM_CODEC.encode(buf, visual);
		Vec3.STREAM_CODEC.encode(buf, start);
		Vec3.STREAM_CODEC.encode(buf, direction);
		buf.writeFloat(radius);
		buf.writeFloat(length);
		buf.writeVarInt(chargeTicks);
		buf.writeVarInt(visibleTicks);
	}

	private static BeamCastPayload read(RegistryFriendlyByteBuf buf) {
		return new BeamCastPayload(buf.readVarInt(), buf.readVarInt(), Identifier.STREAM_CODEC.decode(buf),
				Vec3.STREAM_CODEC.decode(buf), Vec3.STREAM_CODEC.decode(buf),
				buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

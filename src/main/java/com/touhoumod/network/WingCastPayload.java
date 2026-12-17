package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * 서버 → 클라이언트: 시전자 등에 요정 날개 이펙트 시작 ({@link com.touhoumod.skill.fx.WingVisual}).
 * 날개는 시전자 몸을 따라다닌다. 시전이 취소되면 같은 castId로 {@link FxCancelPayload}가 온다.
 *
 * @param castId      시전 번호
 * @param casterId    시전자 엔티티 id
 * @param visual      모습 설정 id
 * @param chargeTicks 시전 시간 (틱). 이 순간 날개가 크게 파닥인다
 */
public record WingCastPayload(int castId, int casterId, Identifier visual, int chargeTicks)
		implements CustomPacketPayload {
	public static final Type<WingCastPayload> TYPE = new Type<>(TouhouMod.id("wing_cast"));
	public static final StreamCodec<RegistryFriendlyByteBuf, WingCastPayload> CODEC =
			StreamCodec.ofMember(WingCastPayload::write, WingCastPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		buf.writeVarInt(casterId);
		Identifier.STREAM_CODEC.encode(buf, visual);
		buf.writeVarInt(chargeTicks);
	}

	private static WingCastPayload read(RegistryFriendlyByteBuf buf) {
		return new WingCastPayload(buf.readVarInt(), buf.readVarInt(), Identifier.STREAM_CODEC.decode(buf),
				buf.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

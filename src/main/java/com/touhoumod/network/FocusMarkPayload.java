package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * 서버 → 클라이언트: 바닥의 카메라 초점 표시 시작 ({@link com.touhoumod.skill.fx.FocusVisual}).
 *
 * @param castId     시전 번호
 * @param casterId   시전자 엔티티 id
 * @param visual     모습 설정 id
 * @param center     표시 가운데 (바닥 윗면 높이)
 * @param delayTicks 판정까지 시간 (틱). 이때 꺾쇠가 판정 크기에 닿으며 번쩍인다
 */
public record FocusMarkPayload(int castId, int casterId, Identifier visual, Vec3 center, int delayTicks)
		implements CustomPacketPayload {
	public static final Type<FocusMarkPayload> TYPE = new Type<>(TouhouMod.id("focus_mark"));
	public static final StreamCodec<RegistryFriendlyByteBuf, FocusMarkPayload> CODEC =
			StreamCodec.ofMember(FocusMarkPayload::write, FocusMarkPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		buf.writeVarInt(casterId);
		Identifier.STREAM_CODEC.encode(buf, visual);
		Vec3.STREAM_CODEC.encode(buf, center);
		buf.writeVarInt(delayTicks);
	}

	private static FocusMarkPayload read(RegistryFriendlyByteBuf buf) {
		return new FocusMarkPayload(buf.readVarInt(), buf.readVarInt(), Identifier.STREAM_CODEC.decode(buf),
				Vec3.STREAM_CODEC.decode(buf), buf.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

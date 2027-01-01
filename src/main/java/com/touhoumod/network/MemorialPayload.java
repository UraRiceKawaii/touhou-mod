package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 서버 → 클라이언트: 르무엔 "강제적인 추모" 시전. 바닥의 조준점 원과, windupTicks 뒤에 떨어지는 탄을 클라이언트가 그린다.
 *
 * @param castId   이펙트 번호 (취소는 {@link FxCancelPayload})
 * @param casterId 시전자 엔티티 id
 * @param marks    원마다 바닥 가운데 위치
 * @param radius   원 반지름 (블록)
 */
public record MemorialPayload(int castId, int casterId, List<Vec3> marks, double radius, int windupTicks)
		implements CustomPacketPayload {
	public static final Type<MemorialPayload> TYPE = new Type<>(TouhouMod.id("memorial"));
	public static final StreamCodec<RegistryFriendlyByteBuf, MemorialPayload> CODEC =
			StreamCodec.ofMember(MemorialPayload::write, MemorialPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		buf.writeVarInt(casterId);
		buf.writeVarInt(marks.size());
		for (Vec3 mark : marks) {
			Vec3.STREAM_CODEC.encode(buf, mark);
		}
		buf.writeDouble(radius);
		buf.writeVarInt(windupTicks);
	}

	private static MemorialPayload read(RegistryFriendlyByteBuf buf) {
		int castId = buf.readVarInt();
		int casterId = buf.readVarInt();
		int count = buf.readVarInt();
		List<Vec3> marks = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			marks.add(Vec3.STREAM_CODEC.decode(buf));
		}
		return new MemorialPayload(castId, casterId, List.copyOf(marks), buf.readDouble(), buf.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

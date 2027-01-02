package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * 서버 → 클라이언트: 집중 돌파의 단계가 바뀌었다. 모두에게 보낸다 (취소는 {@link FxCancelPayload}, 움직임은 {@link BreakthroughMovePayload}).
 *
 * @param castId   이펙트 번호
 * @param casterId 시전자 엔티티 id
 * @param phase    새 단계
 * @param position 표시의 위치 (발)
 * @param radius   범위 반지름 (블록)
 * @param ticks    이 단계의 길이 (틱)
 * @param headroom 표시 위로 천장까지의 높이 (블록)
 * @param yaw      문양의 방향 (시전할 때 시전자가 보던 방향, 도)
 */
public record BreakthroughPayload(int castId, int casterId, Phase phase, Vec3 position, float radius, int ticks,
		float headroom, float yaw) implements CustomPacketPayload {
	public enum Phase {
		/** 준비: 기를 모은다. */
		WINDUP,
		/** 하늘로 사라짐: 표시를 움직인다. */
		AIR,
		/** 표시가 고정됨: 곧 떨어진다. */
		FIXED,
		/** 착륙. */
		LAND
	}

	public static final Type<BreakthroughPayload> TYPE = new Type<>(TouhouMod.id("breakthrough"));
	public static final StreamCodec<RegistryFriendlyByteBuf, BreakthroughPayload> CODEC =
			StreamCodec.ofMember(BreakthroughPayload::write, BreakthroughPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		buf.writeVarInt(casterId);
		buf.writeEnum(phase);
		Vec3.STREAM_CODEC.encode(buf, position);
		buf.writeFloat(radius);
		buf.writeVarInt(ticks);
		buf.writeFloat(headroom);
		buf.writeFloat(yaw);
	}

	private static BreakthroughPayload read(RegistryFriendlyByteBuf buf) {
		return new BreakthroughPayload(buf.readVarInt(), buf.readVarInt(), buf.readEnum(Phase.class),
				Vec3.STREAM_CODEC.decode(buf), buf.readFloat(), buf.readVarInt(), buf.readFloat(), buf.readFloat());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

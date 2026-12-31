package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import com.touhoumod.skill.tenshi.RiftBeam;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 서버 → 클라이언트: 균열 빔(텐시 "전 인류의 비상천") 시전. 시전을 시작할 때 보내고, 균열과 빔을 클라이언트가 그린다.
 *
 * @param castId       이펙트 번호 (취소는 {@link FxCancelPayload}, 가린 방패는 {@link ShieldCutPayload})
 * @param casterId     시전자 엔티티 id
 * @param windupTicks  발사까지 (틱)
 * @param visibleTicks 빔이 보이는 시간 (틱)
 */
public record RiftBeamPayload(int castId, int casterId, RiftBeam beam, int windupTicks, int visibleTicks)
		implements CustomPacketPayload {
	public static final Type<RiftBeamPayload> TYPE = new Type<>(TouhouMod.id("rift_beam"));
	public static final StreamCodec<RegistryFriendlyByteBuf, RiftBeamPayload> CODEC =
			StreamCodec.ofMember(RiftBeamPayload::write, RiftBeamPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		buf.writeVarInt(casterId);
		beam.write(buf);
		buf.writeVarInt(windupTicks);
		buf.writeVarInt(visibleTicks);
	}

	private static RiftBeamPayload read(RegistryFriendlyByteBuf buf) {
		return new RiftBeamPayload(buf.readVarInt(), buf.readVarInt(), RiftBeam.read(buf), buf.readVarInt(),
				buf.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

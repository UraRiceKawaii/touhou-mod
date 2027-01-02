package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * 클라이언트 → 서버: 요석의 우클릭을 떼기 직전에 화면에 마지막으로 그린 조준. 떼었다는 바닐라 패킷보다 먼저 보낸다.
 * 서버는 범위를 확인한 뒤 같은 계산({@code KeystoneSkill#spot})으로 기둥을 세우므로, 보인 자리와 솟는 자리가 같다.
 *
 * @param castId {@link KeystoneAimPayload}로 받은 충전 번호
 * @param origin 계산에 쓴 텐시의 위치 (발)
 * @param yaw    계산에 쓴 수평 시선 (도)
 * @param range  계산에 쓴 거리 (블록)
 */
public record KeystoneReleasePayload(int castId, Vec3 origin, float yaw, double range) implements CustomPacketPayload {
	public static final Type<KeystoneReleasePayload> TYPE = new Type<>(TouhouMod.id("keystone_release"));
	public static final StreamCodec<RegistryFriendlyByteBuf, KeystoneReleasePayload> CODEC =
			StreamCodec.ofMember(KeystoneReleasePayload::write, KeystoneReleasePayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		Vec3.STREAM_CODEC.encode(buf, origin);
		buf.writeFloat(yaw);
		buf.writeDouble(range);
	}

	private static KeystoneReleasePayload read(RegistryFriendlyByteBuf buf) {
		return new KeystoneReleasePayload(buf.readVarInt(), Vec3.STREAM_CODEC.decode(buf), buf.readFloat(),
				buf.readDouble());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

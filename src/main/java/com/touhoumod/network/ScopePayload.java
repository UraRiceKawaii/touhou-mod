package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * 클라이언트 → 서버: 조준경이 있는 총({@code GunSkill.scoped})의 조작. 누르고 있던 시간은 클라이언트가 재서, 핑이 흔들려도
 * 짧게 누른 것과 조준이 섞이지 않는다. 쏠 수 있는지(간격, 탄, 부활 구역)는 서버가 정한다.
 *
 * @param fire   false = 조준할 만큼 눌렀다 (조준 시작), true = 조준한 채 좌클릭했다 (발사)
 * @param origin 쏜 순간 화면의 눈 위치 (서버 위치와 너무 다르면 서버 위치를 쓴다)
 * @param yaw    쏜 순간 보던 방향 (도)
 * @param pitch  〃
 */
public record ScopePayload(boolean fire, Vec3 origin, float yaw, float pitch) implements CustomPacketPayload {
	public static final Type<ScopePayload> TYPE = new Type<>(TouhouMod.id("scope"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ScopePayload> CODEC =
			StreamCodec.ofMember(ScopePayload::write, ScopePayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeBoolean(fire);
		Vec3.STREAM_CODEC.encode(buf, origin);
		buf.writeFloat(yaw);
		buf.writeFloat(pitch);
	}

	private static ScopePayload read(RegistryFriendlyByteBuf buf) {
		return new ScopePayload(buf.readBoolean(), Vec3.STREAM_CODEC.decode(buf), buf.readFloat(), buf.readFloat());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

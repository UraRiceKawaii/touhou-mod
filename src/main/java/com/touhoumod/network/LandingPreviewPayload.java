package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * 서버 → 충전 중인 시전자 하나: 지금 떼면 도착할 위치(발)와 도착 후 범위 공격 반경.
 * 충전 중 매 틱 보내고, 충전이 끝나면(발동, 취소) {@link #hide()}를 보낸다. 시전자 화면에만 그려진다.
 * 위치는 실제 돌진과 같은 계산({@code DashSkill#landing})으로 구한다.
 *
 * @param radius 범위 반경. 0 이하면 숨김
 */
public record LandingPreviewPayload(Vec3 landing, double radius) implements CustomPacketPayload {
	public static final Type<LandingPreviewPayload> TYPE = new Type<>(TouhouMod.id("landing_preview"));
	public static final StreamCodec<RegistryFriendlyByteBuf, LandingPreviewPayload> CODEC =
			StreamCodec.ofMember(LandingPreviewPayload::write, LandingPreviewPayload::read);

	public static LandingPreviewPayload hide() {
		return new LandingPreviewPayload(Vec3.ZERO, 0.0);
	}

	public boolean visible() {
		return radius > 0.0;
	}

	private void write(RegistryFriendlyByteBuf buf) {
		Vec3.STREAM_CODEC.encode(buf, landing);
		buf.writeDouble(radius);
	}

	private static LandingPreviewPayload read(RegistryFriendlyByteBuf buf) {
		return new LandingPreviewPayload(Vec3.STREAM_CODEC.decode(buf), buf.readDouble());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

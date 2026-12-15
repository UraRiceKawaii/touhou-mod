package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * 서버 → 점령 시도 중인 플레이어 하나: 점령 시점(3인칭) 시작 / 끝.
 * 점령 시도에 참여하면 시작, 성공하거나 취소되면(시도에서 빠지면) 끝을 보낸다.
 * 카메라 연출을 끈 플레이어(/touhou settings cutscene off)에게는 보내지 않는다.
 *
 * @param zoneId 점령 중인 점령지 번호. {@link #STOP}이면 점령 시점 끝
 * @param pillar 기둥 중심축 바닥 (처음 카메라가 기둥을 향하게 하는 데 쓴다)
 */
public record CaptureViewPayload(int zoneId, Vec3 pillar) implements CustomPacketPayload {
	public static final int STOP = -1;

	public static final Type<CaptureViewPayload> TYPE = new Type<>(TouhouMod.id("capture_view"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CaptureViewPayload> CODEC =
			StreamCodec.ofMember(CaptureViewPayload::write, CaptureViewPayload::read);

	public static CaptureViewPayload stop() {
		return new CaptureViewPayload(STOP, Vec3.ZERO);
	}

	public boolean active() {
		return zoneId != STOP;
	}

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(zoneId);
		Vec3.STREAM_CODEC.encode(buf, pillar);
	}

	private static CaptureViewPayload read(RegistryFriendlyByteBuf buf) {
		return new CaptureViewPayload(buf.readVarInt(), Vec3.STREAM_CODEC.decode(buf));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

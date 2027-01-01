package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 서버 → 레이싱 참가자 한 명: 그 사람에게 한 번 일어난 일.
 *
 * <ul>
 *   <li>PLACE: 출발 자리나 체크포인트에 놓였다. 멈춘 채 a(yaw, 도)를 향한다.</li>
 *   <li>BUMP: 몸싸움. (a, b) = 밀려날 x, z 거리 (블록). 속도도 줄어든다.</li>
 *   <li>LAP: 한 바퀴를 끝냈다. a = 랩 시간(밀리초), b = 1이면 개인 최고 기록.</li>
 *   <li>FINAL_LAP: 마지막 바퀴 시작.</li>
 * </ul>
 */
public record RaceEventPayload(Kind kind, float a, float b) implements CustomPacketPayload {
	public static final Type<RaceEventPayload> TYPE = new Type<>(TouhouMod.id("race_event"));
	public static final StreamCodec<RegistryFriendlyByteBuf, RaceEventPayload> CODEC =
			StreamCodec.ofMember(RaceEventPayload::write, RaceEventPayload::read);

	public enum Kind {
		PLACE, BUMP, LAP, FINAL_LAP
	}

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeEnum(kind);
		buf.writeFloat(a);
		buf.writeFloat(b);
	}

	private static RaceEventPayload read(RegistryFriendlyByteBuf buf) {
		return new RaceEventPayload(buf.readEnum(Kind.class), buf.readFloat(), buf.readFloat());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 서버 → 시전자 클라이언트 하나: 카메라 모드 시작 (하타테 "풀 파노라마 샷"). 화면이 카메라 화면으로 바뀐다.
 * 카메라 모드가 끝나면(촬영, 취소) 클라이언트는 카메라 모드 효과가 사라진 것을 보고 원래 화면으로 돌아온다.
 *
 * @param halfWidthDeg  뷰파인더 좌우 각도 ({@link com.touhoumod.skill.Viewfinder})
 * @param halfHeightDeg 뷰파인더 위아래 각도
 * @param range         찍을 수 있는 거리 (블록)
 */
public record CameraModePayload(float halfWidthDeg, float halfHeightDeg, float range) implements CustomPacketPayload {
	public static final Type<CameraModePayload> TYPE = new Type<>(TouhouMod.id("camera_mode"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CameraModePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.FLOAT, CameraModePayload::halfWidthDeg,
			ByteBufCodecs.FLOAT, CameraModePayload::halfHeightDeg,
			ByteBufCodecs.FLOAT, CameraModePayload::range,
			CameraModePayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

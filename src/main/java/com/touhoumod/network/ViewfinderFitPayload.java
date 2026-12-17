package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 클라이언트 → 서버: 카메라 모드 중 내 화면에 실제로 그려지는 뷰파인더 크기 (각도). 뷰파인더가 화면보다 커서
 * 화면에 맞게 줄였을 때 판정도 같이 줄이기 위해 보낸다. 서버는 설정한 크기보다 크게는 받아들이지 않는다 (줄이기만 가능).
 *
 * @param halfWidthDeg  좌우 각도 (도)
 * @param halfHeightDeg 위아래 각도 (도)
 */
public record ViewfinderFitPayload(float halfWidthDeg, float halfHeightDeg) implements CustomPacketPayload {
	public static final Type<ViewfinderFitPayload> TYPE = new Type<>(TouhouMod.id("viewfinder_fit"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ViewfinderFitPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.FLOAT, ViewfinderFitPayload::halfWidthDeg,
			ByteBufCodecs.FLOAT, ViewfinderFitPayload::halfHeightDeg,
			ViewfinderFitPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

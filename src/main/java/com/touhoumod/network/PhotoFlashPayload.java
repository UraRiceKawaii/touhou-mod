package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * 서버 → 클라이언트: 촬영 순간 (하타테 "풀 파노라마 샷"). 시전자 화면은 전체가 하얗게 번쩍이고,
 * 찍힌 대상의 몸은 짧게 하얗게 번쩍인다 (모두에게 보임).
 *
 * @param casterId  시전자 엔티티 id
 * @param targetIds 찍힌 대상 엔티티 id
 */
public record PhotoFlashPayload(int casterId, List<Integer> targetIds) implements CustomPacketPayload {
	public static final Type<PhotoFlashPayload> TYPE = new Type<>(TouhouMod.id("photo_flash"));
	public static final StreamCodec<RegistryFriendlyByteBuf, PhotoFlashPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, PhotoFlashPayload::casterId,
			ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), PhotoFlashPayload::targetIds,
			PhotoFlashPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

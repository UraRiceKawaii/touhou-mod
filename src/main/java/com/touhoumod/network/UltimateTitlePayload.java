package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 서버 → 시전자 클라이언트 하나: 궁극기 이름을 화면 가운데 아래쪽에 크게 띄운다 (컷신이 이름을 띄우지 않을 때).
 *
 * @param titleKey 궁극기 이름의 번역 키 (궁극기 아이템 이름)
 */
public record UltimateTitlePayload(String titleKey) implements CustomPacketPayload {
	public static final Type<UltimateTitlePayload> TYPE = new Type<>(TouhouMod.id("ultimate_title"));
	public static final StreamCodec<RegistryFriendlyByteBuf, UltimateTitlePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, UltimateTitlePayload::titleKey,
			UltimateTitlePayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

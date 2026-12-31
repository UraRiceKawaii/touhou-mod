package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 서버 → 클라이언트: 게임 필드에 보여 줄 텐시의 날씨 ({@code skill.tenshi.FieldWeather}). 바뀔 때와 접속할 때 보낸다.
 *
 * @param weather   날씨 id ({@code skill.tenshi.Weather#id()}). 빈 문자열이면 없음 (나머지 값은 의미 없음)
 * @param dimension 필드의 차원 id
 * @param minX      필드 범위 (블록 경계, 끝 값은 포함하지 않음)
 */
public record FieldWeatherPayload(String weather, String dimension, int minX, int minY, int minZ, int maxX, int maxY,
		int maxZ) implements CustomPacketPayload {
	public static final FieldWeatherPayload NONE = new FieldWeatherPayload("", "", 0, 0, 0, 0, 0, 0);

	public static final Type<FieldWeatherPayload> TYPE = new Type<>(TouhouMod.id("field_weather"));
	public static final StreamCodec<RegistryFriendlyByteBuf, FieldWeatherPayload> CODEC =
			StreamCodec.ofMember(FieldWeatherPayload::write, FieldWeatherPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeUtf(weather);
		buf.writeUtf(dimension);
		buf.writeInt(minX);
		buf.writeInt(minY);
		buf.writeInt(minZ);
		buf.writeInt(maxX);
		buf.writeInt(maxY);
		buf.writeInt(maxZ);
	}

	private static FieldWeatherPayload read(RegistryFriendlyByteBuf buf) {
		return new FieldWeatherPayload(buf.readUtf(), buf.readUtf(), buf.readInt(), buf.readInt(), buf.readInt(),
				buf.readInt(), buf.readInt(), buf.readInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

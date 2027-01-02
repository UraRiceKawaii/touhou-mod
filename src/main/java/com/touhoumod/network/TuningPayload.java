package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 서버 → 클라이언트: 수치 파일({@code TuningFile}) 하나의 내용. 접속할 때와 {@code /touhou <id> reload} 때 보낸다.
 *
 * @param id     어느 파일인지 (drive, keystone)
 * @param values 수치 (파일의 항목 순서)
 */
public record TuningPayload(String id, double[] values) implements CustomPacketPayload {
	public static final Type<TuningPayload> TYPE = new Type<>(TouhouMod.id("tuning"));
	public static final StreamCodec<RegistryFriendlyByteBuf, TuningPayload> CODEC =
			StreamCodec.ofMember(TuningPayload::write, TuningPayload::read);
	private static final int MAX_VALUES = 256;

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeUtf(id);
		buf.writeVarInt(values.length);
		for (double value : values) {
			buf.writeDouble(value);
		}
	}

	private static TuningPayload read(RegistryFriendlyByteBuf buf) {
		String id = buf.readUtf();
		int size = buf.readVarInt();
		if (size < 0 || size > MAX_VALUES) {
			throw new IllegalArgumentException("수치 개수가 잘못됨: " + size);
		}
		double[] values = new double[size];
		for (int i = 0; i < values.length; i++) {
			values[i] = buf.readDouble();
		}
		return new TuningPayload(id, values);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

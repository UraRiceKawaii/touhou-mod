package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 서버 → 클라이언트: 휠체어 주행 수치 ({@code DriveTuning}). 접속할 때와 {@code /touhou drive reload} 때 보낸다. */
public record DriveTuningPayload(double[] values) implements CustomPacketPayload {
	public static final Type<DriveTuningPayload> TYPE = new Type<>(TouhouMod.id("drive_tuning"));
	public static final StreamCodec<RegistryFriendlyByteBuf, DriveTuningPayload> CODEC =
			StreamCodec.ofMember(DriveTuningPayload::write, DriveTuningPayload::read);
	private static final int MAX_VALUES = 256;

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(values.length);
		for (double value : values) {
			buf.writeDouble(value);
		}
	}

	private static DriveTuningPayload read(RegistryFriendlyByteBuf buf) {
		int size = buf.readVarInt();
		if (size < 0 || size > MAX_VALUES) {
			throw new IllegalArgumentException("주행 수치 개수가 잘못됨: " + size);
		}
		double[] values = new double[size];
		for (int i = 0; i < values.length; i++) {
			values[i] = buf.readDouble();
		}
		return new DriveTuningPayload(values);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

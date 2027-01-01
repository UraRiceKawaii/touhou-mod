package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 서버 → 주변의 다른 클라이언트: 주행 중인 휠체어의 모습 (매 틱). 주행이 시작되고 끝나는 것은 {@code StatusMarkers}로 안다. */
public record DriveViewPayload(int entityId, DriveView view) implements CustomPacketPayload {
	public static final Type<DriveViewPayload> TYPE = new Type<>(TouhouMod.id("drive_view"));
	public static final StreamCodec<RegistryFriendlyByteBuf, DriveViewPayload> CODEC =
			StreamCodec.ofMember(DriveViewPayload::write, DriveViewPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(entityId);
		view.write(buf);
	}

	private static DriveViewPayload read(RegistryFriendlyByteBuf buf) {
		return new DriveViewPayload(buf.readVarInt(), DriveView.read(buf));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

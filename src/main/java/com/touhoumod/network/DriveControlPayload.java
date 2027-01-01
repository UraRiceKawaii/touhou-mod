package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 클라이언트 → 서버: 휠체어를 운전하는 본인이 매 틱 보내는 차체 모습. 서버는 다른 플레이어에게 전해 준다({@link DriveViewPayload}).
 * 위치와 속도는 바닐라 이동 패킷으로 가고, 여기에는 모습만 들어 있다.
 *
 * @param end 우클릭으로 주행을 끝냄 (true면 나머지는 쓰지 않음)
 */
public record DriveControlPayload(boolean end, DriveView view) implements CustomPacketPayload {
	public static final Type<DriveControlPayload> TYPE = new Type<>(TouhouMod.id("drive_control"));
	public static final StreamCodec<RegistryFriendlyByteBuf, DriveControlPayload> CODEC =
			StreamCodec.ofMember(DriveControlPayload::write, DriveControlPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeBoolean(end);
		view.write(buf);
	}

	private static DriveControlPayload read(RegistryFriendlyByteBuf buf) {
		return new DriveControlPayload(buf.readBoolean(), DriveView.read(buf));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

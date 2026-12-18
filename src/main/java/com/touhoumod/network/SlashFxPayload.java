package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * 서버 → 클라이언트: 베기 자국 하나 ({@link com.touhoumod.skill.fx.SlashVisual}).
 *
 * @param casterId 시전자 엔티티 id (시전자 화면에서는 반투명)
 * @param center   베기 자국 가운데
 * @param forward  베는 사람이 바라보는 방향 (수평 단위 벡터). 자국은 이 방향에 수직인 면에 그어진다
 */
public record SlashFxPayload(int casterId, Identifier visual, Vec3 center, Vec3 forward)
		implements CustomPacketPayload {
	public static final Type<SlashFxPayload> TYPE = new Type<>(TouhouMod.id("slash_fx"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SlashFxPayload> CODEC =
			StreamCodec.ofMember(SlashFxPayload::write, SlashFxPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(casterId);
		Identifier.STREAM_CODEC.encode(buf, visual);
		Vec3.STREAM_CODEC.encode(buf, center);
		Vec3.STREAM_CODEC.encode(buf, forward);
	}

	private static SlashFxPayload read(RegistryFriendlyByteBuf buf) {
		return new SlashFxPayload(buf.readVarInt(), Identifier.STREAM_CODEC.decode(buf), Vec3.STREAM_CODEC.decode(buf),
				Vec3.STREAM_CODEC.decode(buf));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

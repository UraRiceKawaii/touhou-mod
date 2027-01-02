package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * 서버 → 본인: 화면 복구. 서버가 알고 있는 진짜 상태 효과 목록을 알려 줘서, 클라이언트에만 남은 효과를 지우게 한다.
 *
 * @param reset   명령어로 시작한 복구라 클라이언트가 화면도 복구해야 하는지 (키로 시작했으면 이미 했으므로 false)
 * @param effects 지금 걸려 있는 모든 상태 효과 id
 */
public record ViewSyncPayload(boolean reset, List<Identifier> effects) implements CustomPacketPayload {
	public static final Type<ViewSyncPayload> TYPE = new Type<>(TouhouMod.id("view_sync"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ViewSyncPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.BOOL, ViewSyncPayload::reset,
			Identifier.STREAM_CODEC.apply(ByteBufCodecs.list()), ViewSyncPayload::effects,
			ViewSyncPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

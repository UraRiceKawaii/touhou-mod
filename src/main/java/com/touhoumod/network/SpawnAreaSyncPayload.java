package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import com.touhoumod.respawn.SpawnArea;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * 서버 → 클라이언트: 모든 팀 부활 지역 (클라이언트도 같은 보이지 않는 벽으로 막아 화면이 끊기지 않게).
 * 접속할 때, 부활 포인트 설치/삭제, 크기 변경 때 보낸다.
 */
public record SpawnAreaSyncPayload(List<SpawnArea> areas) implements CustomPacketPayload {
	public static final Type<SpawnAreaSyncPayload> TYPE = new Type<>(TouhouMod.id("spawn_area_sync"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SpawnAreaSyncPayload> CODEC = StreamCodec.composite(
			SpawnArea.STREAM_CODEC.apply(ByteBufCodecs.list()), SpawnAreaSyncPayload::areas, SpawnAreaSyncPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

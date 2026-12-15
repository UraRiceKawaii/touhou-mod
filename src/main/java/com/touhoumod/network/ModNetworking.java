package com.touhoumod.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.atomic.AtomicInteger;

/** 모드 패킷 등록과 보내기. */
public final class ModNetworking {
	/** 이 거리 안의 플레이어에게 이펙트 패킷을 보낸다 (블록). 이펙트 크기보다 넉넉하게. */
	public static final double FX_RANGE = 160.0;

	private static final AtomicInteger NEXT_CAST_ID = new AtomicInteger();

	private ModNetworking() {
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(BeamCastPayload.TYPE, BeamCastPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(BladeCastPayload.TYPE, BladeCastPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(FxCancelPayload.TYPE, FxCancelPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(CutscenePayload.TYPE, CutscenePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(CaptureViewPayload.TYPE, CaptureViewPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ZoneSyncPayload.TYPE, ZoneSyncPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(MatchSyncPayload.TYPE, MatchSyncPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(LevelSyncPayload.TYPE, LevelSyncPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(PlayerStatusPayload.TYPE, PlayerStatusPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SpawnAreaSyncPayload.TYPE, SpawnAreaSyncPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(LandingPreviewPayload.TYPE, LandingPreviewPayload.CODEC);
	}

	/** 렌더링 이펙트 하나에 붙이는 번호 (취소 패킷에서 같은 번호를 쓴다). */
	public static int nextCastId() {
		return NEXT_CAST_ID.incrementAndGet();
	}

	/** pos 주변의, 이 패킷을 받을 수 있는(모드가 설치된) 플레이어 모두에게 보낸다. */
	public static void sendAround(ServerLevel level, Vec3 pos, CustomPacketPayload payload) {
		for (ServerPlayer player : PlayerLookup.around(level, pos, FX_RANGE)) {
			if (ServerPlayNetworking.canSend(player, payload.type())) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}
}

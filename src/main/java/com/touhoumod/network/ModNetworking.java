package com.touhoumod.network;

import com.touhoumod.skill.fx.UltimateFx;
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
		PayloadTypeRegistry.clientboundPlay().register(BurstCastPayload.TYPE, BurstCastPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(WingCastPayload.TYPE, WingCastPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(StatusMarkersPayload.TYPE, StatusMarkersPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(FocusMarkPayload.TYPE, FocusMarkPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(CameraModePayload.TYPE, CameraModePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(PhotoFlashPayload.TYPE, PhotoFlashPayload.CODEC);
		// 클라이언트 → 서버
		PayloadTypeRegistry.serverboundPlay().register(ViewSyncRequestPayload.TYPE, ViewSyncRequestPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ViewfinderFitPayload.TYPE, ViewfinderFitPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SidearmFirePayload.TYPE, SidearmFirePayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(KeystoneReleasePayload.TYPE, KeystoneReleasePayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ScopePayload.TYPE, ScopePayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(DriveControlPayload.TYPE, DriveControlPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(BreakthroughInputPayload.TYPE, BreakthroughInputPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(DriveViewPayload.TYPE, DriveViewPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(DriveTuningPayload.TYPE, DriveTuningPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(MemorialPayload.TYPE, MemorialPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(RaceStatePayload.TYPE, RaceStatePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(RaceEventPayload.TYPE, RaceEventPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(RaceResultPayload.TYPE, RaceResultPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ShieldWallPayload.TYPE, ShieldWallPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ShieldCutPayload.TYPE, ShieldCutPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(BreakthroughPayload.TYPE, BreakthroughPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(BreakthroughMovePayload.TYPE, BreakthroughMovePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(PillarPayload.TYPE, PillarPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(RiftBeamPayload.TYPE, RiftBeamPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(FxCancelPayload.TYPE, FxCancelPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(CutscenePayload.TYPE, CutscenePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(UltimateTitlePayload.TYPE, UltimateTitlePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(CaptureViewPayload.TYPE, CaptureViewPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ZoneSyncPayload.TYPE, ZoneSyncPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(MatchSyncPayload.TYPE, MatchSyncPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(FieldWeatherPayload.TYPE, FieldWeatherPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(MatchModePayload.TYPE, MatchModePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(FfaArenaPayload.TYPE, FfaArenaPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(FfaStatePayload.TYPE, FfaStatePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(FfaResultPayload.TYPE, FfaResultPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(LevelSyncPayload.TYPE, LevelSyncPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(PlayerStatusPayload.TYPE, PlayerStatusPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(MatchResultPayload.TYPE, MatchResultPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(TeamEffectsPayload.TYPE, TeamEffectsPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SpawnAreaSyncPayload.TYPE, SpawnAreaSyncPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(LandingPreviewPayload.TYPE, LandingPreviewPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(KeystoneAimPayload.TYPE, KeystoneAimPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(RopeFxPayload.TYPE, RopeFxPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SlashFxPayload.TYPE, SlashFxPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(GunShotPayload.TYPE, GunShotPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(GunStatePayload.TYPE, GunStatePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(GunHitPayload.TYPE, GunHitPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ViewSyncPayload.TYPE, ViewSyncPayload.CODEC);
	}

	/** 렌더링 이펙트 하나에 붙이는 번호 (취소 패킷에서 같은 번호를 쓴다). */
	public static int nextCastId() {
		return NEXT_CAST_ID.incrementAndGet();
	}

	/** pos 주변({@link #FX_RANGE} 안)의, 이 패킷을 받을 수 있는(모드가 설치된) 플레이어 모두에게 보낸다. 궁극기 범위 안이면 거리 제한 없음. */
	public static void sendAround(ServerLevel level, Vec3 pos, CustomPacketPayload payload) {
		// 궁극기(마법진, 레이저, 검기 등)는 거리와 상관없이 같은 월드의 모든 플레이어에게 (UltimateFx)
		Iterable<ServerPlayer> targets = UltimateFx.active() ? level.players() : PlayerLookup.around(level, pos, FX_RANGE);
		for (ServerPlayer player : targets) {
			if (ServerPlayNetworking.canSend(player, payload.type())) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}
}

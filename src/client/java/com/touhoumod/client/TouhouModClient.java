package com.touhoumod.client;

import com.touhoumod.client.render.WheelchairRender;
import com.touhoumod.client.wheelchair.WheelchairPreviewLayer;
import com.touhoumod.client.wheelchair.Wheelchairs;
import com.touhoumod.client.drive.DriveViews;
import com.touhoumod.client.drive.SpeedLinesHud;
import com.touhoumod.client.race.RaceClient;
import com.touhoumod.client.race.RaceHud;
import com.touhoumod.client.race.RaceResultScreen;
import com.touhoumod.client.fx.MemorialHalo;
import com.touhoumod.client.drive.DriveClient;
import com.touhoumod.client.scope.ScopeHud;
import com.touhoumod.client.scope.ScopeClient;
import com.touhoumod.character.roster.Lemuen;
import com.touhoumod.client.ffa.FfaClientState;
import com.touhoumod.client.ffa.FfaCrowns;
import com.touhoumod.client.ffa.FfaHud;
import com.touhoumod.client.ffa.FfaResultClientState;
import com.touhoumod.client.ffa.FfaZoneClient;
import com.touhoumod.client.ffa.FfaZoneWorld;
import com.touhoumod.client.ffa.FfaLabelsHud;
import com.touhoumod.client.ffa.FfaWorldMarkers;
import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.cutscene.CaptureViewHud;
import com.touhoumod.client.cutscene.CutsceneHud;
import com.touhoumod.client.cutscene.UltimateTitleHud;
import com.touhoumod.client.fx.ClientFx;
import com.touhoumod.client.fx.FieldWeatherView;
import com.touhoumod.client.fx.FrenzyWings;
import com.touhoumod.client.fx.GunEffects;
import com.touhoumod.client.fx.GunReloadPose;
import com.touhoumod.client.hud.GunAmmoHud;
import com.touhoumod.client.hud.GunCrosshairHud;
import com.touhoumod.character.roster.Exia;
import com.touhoumod.character.roster.Hoshino;
import com.touhoumod.character.roster.Junko;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.client.fx.BodyTints;
import com.touhoumod.client.fx.DazedStars;
import com.touhoumod.client.fx.DefenseShields;
import com.touhoumod.client.fx.GazeEyes;
import com.touhoumod.client.fx.InvisibleHaze;
import com.touhoumod.client.fx.RopeEffects;
import com.touhoumod.client.fx.SlashEffects;
import com.touhoumod.client.fx.ReviveGuardIcons;
import com.touhoumod.client.fx.StatusMarkersClient;
import com.touhoumod.client.hatate.HatateClient;
import com.touhoumod.client.fx.DustBlindView;
import com.touhoumod.client.fx.LandingPreview;
import com.touhoumod.client.hud.MatchClientState;
import com.touhoumod.client.hud.MatchHud;
import com.touhoumod.client.hud.UltGaugeHud;
import com.touhoumod.client.level.LevelClientState;
import com.touhoumod.client.level.LevelHud;
import com.touhoumod.client.level.PlayerListHud;
import com.touhoumod.client.result.MatchResultClientState;
import com.touhoumod.client.status.BuffBarHud;
import com.touhoumod.client.status.GazeScreenHud;
import com.touhoumod.client.status.TeamEffectsClientState;
import com.touhoumod.client.tooltip.SkillTooltips;
import com.touhoumod.client.view.ViewReset;
import com.touhoumod.client.view.ViewWatch;
import com.touhoumod.client.zone.SpawnAreaClientSync;
import com.touhoumod.client.zone.ZoneClientState;
import com.touhoumod.client.zone.ZoneWaypointHud;
import com.touhoumod.client.zone.ZoneWorldMarkers;
import net.fabricmc.api.ClientModInitializer;

public class TouhouModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		FieldWeatherView.register(); // 하늘을 물들이므로 다른 이펙트보다 먼저 그려지도록 맨 앞에
		ClientFx.register();
		SkillTooltips.register();
		StatusMarkersClient.register();
		ReviveGuardIcons.register();
		DazedStars.register();
		BodyTints.register();
		DefenseShields.register();
		FrenzyWings.register();
		GunEffects.register();
		GunReloadPose.register();
		InvisibleHaze.register();
		RopeEffects.register();
		SlashEffects.register();
		GazeEyes.register();
		HatateClient.register();
		LandingPreview.register();
		DustBlindView.register();
		ZoneClientState.register();
		ZoneWorldMarkers.register();
		MatchClientState.register();
		MatchHud.register();
		UltGaugeHud.register();
		GunAmmoHud.register();
		// 엑시아 조준점 (엑시아를 고른 본인 화면만, 발포 중독증 중에는 화려한 조준점)
		GunCrosshairHud.register(Exia.ID, Exia.SKY_SWEEP, Exia.CROSSHAIR, ModEffects.FIRING_FRENZY);
		GunCrosshairHud.register(Junko.ID, Junko.TABLE_OUTLAW, Junko.CROSSHAIR, null);
		GunCrosshairHud.register(Hoshino.ID, Hoshino.EYE_OF_HORUS, Hoshino.CROSSHAIR, null, Hoshino.SIDEARM);
		GunCrosshairHud.register(Lemuen.ID, Lemuen.GUARDIAN_RIFLE, Lemuen.CROSSHAIR, null);
		ScopeClient.register();
		ScopeHud.register(); // 조준점을 숨기므로 조준점들을 등록한 뒤에
		DriveClient.register();
		DriveViews.register();
		SpeedLinesHud.register();
		MemorialHalo.register();
		Wheelchairs.register();
		WheelchairRender.register();
		WheelchairPreviewLayer.register();
		LevelClientState.register();
		LevelHud.register();
		PlayerListHud.register();
		MatchResultClientState.register();
		TeamEffectsClientState.register();
		BuffBarHud.register();
		GazeScreenHud.register(); // 무의식의 시선을 당한 본인 화면
		SpawnAreaClientSync.register();
		ZoneWaypointHud.register();
		FfaClientState.register();
		FfaWorldMarkers.register();
		FfaLabelsHud.register();
		FfaZoneClient.register();
		FfaZoneWorld.register();
		FfaCrowns.register();
		FfaHud.register();
		FfaResultClientState.register();
		RaceClient.register();
		RaceHud.register();
		RaceResultScreen.register();
		CameraControl.register();
		ViewWatch.register();
		ViewReset.register();
		CaptureViewHud.register();
		UltimateTitleHud.register(); // 궁극기 이름 (컷신이 없을 때)
		CutsceneHud.register(); // 다른 HUD 위에 그려지도록 마지막에 등록
	}
}

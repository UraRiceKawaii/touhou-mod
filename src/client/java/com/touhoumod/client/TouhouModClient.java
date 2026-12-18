package com.touhoumod.client;

import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.cutscene.CaptureViewHud;
import com.touhoumod.client.cutscene.CutsceneHud;
import com.touhoumod.client.cutscene.UltimateTitleHud;
import com.touhoumod.client.fx.ClientFx;
import com.touhoumod.client.fx.DazedStars;
import com.touhoumod.client.fx.DefenseShields;
import com.touhoumod.client.fx.GazeEyes;
import com.touhoumod.client.fx.InvisibleHaze;
import com.touhoumod.client.fx.RopeEffects;
import com.touhoumod.client.fx.SlashEffects;
import com.touhoumod.client.fx.ReviveGuardIcons;
import com.touhoumod.client.fx.StatusMarkersClient;
import com.touhoumod.client.hatate.HatateClient;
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
import com.touhoumod.client.zone.SpawnAreaClientSync;
import com.touhoumod.client.zone.ZoneClientState;
import com.touhoumod.client.zone.ZoneWaypointHud;
import com.touhoumod.client.zone.ZoneWorldMarkers;
import net.fabricmc.api.ClientModInitializer;

public class TouhouModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientFx.register();
		StatusMarkersClient.register();
		ReviveGuardIcons.register();
		DazedStars.register();
		DefenseShields.register();
		InvisibleHaze.register();
		RopeEffects.register();
		SlashEffects.register();
		GazeEyes.register();
		HatateClient.register();
		LandingPreview.register();
		ZoneClientState.register();
		ZoneWorldMarkers.register();
		MatchClientState.register();
		MatchHud.register();
		UltGaugeHud.register();
		LevelClientState.register();
		LevelHud.register();
		PlayerListHud.register();
		MatchResultClientState.register();
		TeamEffectsClientState.register();
		BuffBarHud.register();
		GazeScreenHud.register(); // 무의식의 시선을 당한 본인 화면
		SpawnAreaClientSync.register();
		ZoneWaypointHud.register();
		CameraControl.register();
		CaptureViewHud.register();
		UltimateTitleHud.register(); // 궁극기 이름 (컷신이 없을 때)
		CutsceneHud.register(); // 다른 HUD 위에 그려지도록 마지막에 등록
	}
}

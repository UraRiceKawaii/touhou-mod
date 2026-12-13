package com.touhoumod.client;

import com.touhoumod.client.fx.ClientFx;
import com.touhoumod.client.hud.MatchClientState;
import com.touhoumod.client.hud.MatchHud;
import com.touhoumod.client.hud.UltGaugeHud;
import com.touhoumod.client.zone.ZoneClientState;
import com.touhoumod.client.zone.ZoneWorldMarkers;
import net.fabricmc.api.ClientModInitializer;

public class TouhouModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientFx.register();
		ZoneClientState.register();
		ZoneWorldMarkers.register();
		MatchClientState.register();
		MatchHud.register();
		UltGaugeHud.register();
	}
}

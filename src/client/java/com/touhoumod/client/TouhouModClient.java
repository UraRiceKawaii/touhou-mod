package com.touhoumod.client;

import com.touhoumod.client.fx.ClientFx;
import net.fabricmc.api.ClientModInitializer;

public class TouhouModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientFx.register();
	}
}

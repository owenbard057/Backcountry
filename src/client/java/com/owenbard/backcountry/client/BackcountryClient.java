package com.owenbard.backcountry.client;

import com.owenbard.backcountry.Backcountry;
import net.fabricmc.api.ClientModInitializer;

public final class BackcountryClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		Backcountry.LOGGER.debug("Backcountry client entrypoint initialized.");
	}
}
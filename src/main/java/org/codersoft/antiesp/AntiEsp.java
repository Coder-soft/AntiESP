package org.codersoft.antiesp;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AntiEsp implements ModInitializer {
	public static final String MOD_ID = "antiesp";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static AntiEspConfig config = new AntiEspConfig();

	public static AntiEspConfig config() {
		return config;
	}

	public static void reloadConfig() {
		config = AntiEspConfig.load();
	}

	@Override
	public void onInitialize() {
		config = AntiEspConfig.load();

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> AntiEspCommands.register(dispatcher));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> DecoyManager.onDisconnect(handler.player));
		ServerTickEvents.END_SERVER_TICK.register(DecoyManager::tick);
		ServerLifecycleEvents.SERVER_STOPPING.register(DecoyManager::onServerStopping);

		LOGGER.info("AntiESP initialized: enabled={}, players={} ({}), mobs={} ({}), items={} ({}), blocks={} ({}), storage={} ({}), radius={}",
				config.enabled,
				config.playersEnabled, config.decoysPerPlayer,
				config.fakeMobsEnabled, config.fakeMobsPerPlayer,
				config.fakeItemsEnabled, config.fakeItemsPerPlayer,
				config.fakeBlocksEnabled, config.fakeBlocksPerPlayer,
				config.fakeStorageEnabled, config.fakeStoragePerPlayer,
				config.radius);
	}
}

package org.codersoft.antiesp;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AntiEsp implements ModInitializer {
	public static final String MOD_ID = "antiesp";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static volatile AntiEspConfig config = new AntiEspConfig();

	public static AntiEspConfig config() {
		return config;
	}

	public static void reloadConfig() {
		AntiEspConfig loaded = AntiEspConfig.load();
		if (loaded.validateMaskFillers()) {
			loaded.save();
		}
		config = loaded;
		BlockMasker.reload(loaded);
	}

	@Override
	public void onInitialize() {
		config = AntiEspConfig.load();
		BlockMasker.reload(config);

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> AntiEspCommands.register(dispatcher));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			DecoyManager.onDisconnect(handler.player);
			BlockMasker.onDisconnect(handler.player);
		});
		ServerTickEvents.END_SERVER_TICK.register(DecoyManager::tick);
		ServerTickEvents.END_SERVER_TICK.register(BlockMasker::tick);
		ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) ->
				BlockMasker.onChunkUnload(level.dimension(),
						Compat.chunkPosX(chunk.getPos()), Compat.chunkPosZ(chunk.getPos())));
		ServerLifecycleEvents.SERVER_STARTING.register(server -> {
			AntiEspConfig current = config;
			if (current.validateMaskFillers()) {
				current.save();
			}
			BlockMasker.reload(current);
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(DecoyManager::onServerStopping);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> BlockMasker.onServerStopping());
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> DecoyPackets.clear());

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

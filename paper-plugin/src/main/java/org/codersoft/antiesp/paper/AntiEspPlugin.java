package org.codersoft.antiesp.paper;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Logger;

public final class AntiEspPlugin extends JavaPlugin implements Listener {
	public static final Logger LOGGER = Logger.getLogger("AntiESP");

	private static AntiEspPlugin instance;
	private static volatile AntiEspConfig config = new AntiEspConfig(null);

	public static AntiEspConfig config() {
		return config;
	}

	public static AntiEspPlugin instance() {
		return instance;
	}

	public static void reloadAntiEspConfig() {
		AntiEspConfig loaded = AntiEspConfig.load(instance.getDataFolder().toPath().resolve("antiesp.json"));
		config = loaded;
		BlockMasker.reload(loaded);
	}

	@Override
	public void onEnable() {
		instance = this;
		reloadAntiEspConfig();

		AntiEspCommand command = new AntiEspCommand();
		PluginCommand antiesp = getCommand("antiesp");
		if (antiesp != null) {
			antiesp.setExecutor(command);
			antiesp.setTabCompleter(command);
		}
		Bukkit.getPluginManager().registerEvents(this, this);
		Bukkit.getScheduler().runTaskTimer(this, () -> {
			DecoyManager.tick();
			BlockMasker.tick();
		}, 1L, 1L);
		PacketMaskHandler.attachAll();

		LOGGER.info(String.format(
				"AntiESP initialized: enabled=%s, players=%s (%d), mobs=%s (%d), items=%s (%d), blocks=%s (%d), storage=%s (%d), radius=%.1f",
				config.enabled,
				config.playersEnabled, config.decoysPerPlayer,
				config.fakeMobsEnabled, config.fakeMobsPerPlayer,
				config.fakeItemsEnabled, config.fakeItemsPerPlayer,
				config.fakeBlocksEnabled, config.fakeBlocksPerPlayer,
				config.fakeStorageEnabled, config.fakeStoragePerPlayer,
				config.radius));
	}

	@Override
	public void onDisable() {
		Bukkit.getScheduler().cancelTasks(this);
		PacketMaskHandler.detachAll();
		DecoyManager.clearAll();
		DecoyManager.onServerStopping();
		BlockMasker.onServerStopping();
		DecoyPackets.clear();
	}

	@EventHandler
	public void onPlayerJoin(PlayerJoinEvent event) {
		PacketMaskHandler.updateContext(event.getPlayer());
	}

	@EventHandler
	public void onPlayerRespawn(PlayerRespawnEvent event) {
		PacketMaskHandler.updateContext(event.getPlayer());
	}

	@EventHandler
	public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
		PacketMaskHandler.updateContext(event.getPlayer());
	}

	@EventHandler
	public void onPlayerQuit(PlayerQuitEvent event) {
		PacketMaskHandler.detach(event.getPlayer());
		DecoyManager.onDisconnect(event.getPlayer());
		try {
			ServerPlayer handle = ((CraftPlayer) event.getPlayer()).getHandle();
			BlockMasker.onDisconnect(handle);
		} catch (Throwable ignored) {
			// Player handle may already be unavailable during quit.
		}
	}

	@EventHandler
	public void onChunkUnload(ChunkUnloadEvent event) {
		try {
			ServerLevel level = ((CraftWorld) event.getWorld()).getHandle();
			BlockMasker.onChunkUnload(level.dimension(), event.getChunk().getX(), event.getChunk().getZ());
		} catch (Throwable ignored) {
			// World may be shutting down during chunk unload.
		}
	}
}

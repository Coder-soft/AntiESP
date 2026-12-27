package org.codersoft.antiesp.paper;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Logger;

public final class AntiEspPlugin extends JavaPlugin implements Listener {
	public static final Logger LOGGER = Logger.getLogger("AntiESP");

	private static AntiEspPlugin instance;
	private static AntiEspConfig config = new AntiEspConfig(null);

	public static AntiEspConfig config() {
		return config;
	}

	public static AntiEspPlugin instance() {
		return instance;
	}

	public static void reloadAntiEspConfig() {
		config = AntiEspConfig.load(instance.getDataFolder().toPath().resolve("antiesp.json"));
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
		Bukkit.getScheduler().runTaskTimer(this, DecoyManager::tick, 1L, 1L);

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
		DecoyManager.clearAll();
		DecoyManager.onServerStopping();
	}

	@EventHandler
	public void onPlayerQuit(PlayerQuitEvent event) {
		DecoyManager.onDisconnect(event.getPlayer());
	}
}

package org.codersoft.antiesp.paper;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class AntiEspCommand implements CommandExecutor, TabCompleter {
	private static final List<String> FEATURES = List.of("players", "mobs", "items", "blocks", "storage");
	private static final String USAGE = "Usage: /antiesp <status|toggle|count|mobs|items|blocks|storage|radius|invisible|listed|feature|reload|respawn|clear>";

	@Override
	public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
		if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
			AntiEspConfig c = AntiEspPlugin.config();
			String mine = sender instanceof Player player ? " (you: " + DecoyManager.countFor(player) + ")" : "";
			sender.sendMessage(String.format(
					"[AntiESP] enabled=%s count=%d active=%d%s radius=%.1f invisible=%s listed=%s "
							+ "features[players=%s mobs=%s items=%s blocks=%s storage=%s] "
							+ "active[players=%d mobs=%d items=%d blocks=%d storage=%d]",
					c.enabled, c.decoysPerPlayer, DecoyManager.activeCount(), mine,
					c.radius, c.invisible, c.listed,
					onOff(c.playersEnabled), onOff(c.fakeMobsEnabled), onOff(c.fakeItemsEnabled),
					onOff(c.fakeBlocksEnabled), onOff(c.fakeStorageEnabled),
					DecoyManager.activePlayers(), DecoyManager.activeMobs(), DecoyManager.activeItems(),
					DecoyManager.activeBlocks(), DecoyManager.activeStorage()));
			return true;
		}

		if (!hasAdmin(sender)) {
			sender.sendMessage("[AntiESP] You do not have permission to use this command.");
			return true;
		}

		switch (args[0].toLowerCase(Locale.ROOT)) {
			case "toggle" -> {
				if (!isOnOff(args)) {
					sender.sendMessage("[AntiESP] Usage: /antiesp toggle <on|off>");
					return true;
				}
				boolean enabled = args[1].equalsIgnoreCase("on");
				AntiEspConfig c = AntiEspPlugin.config();
				c.enabled = enabled;
				c.save();
				if (!enabled) {
					DecoyManager.clearAll();
				}
				sender.sendMessage("[AntiESP] " + (enabled ? "enabled" : "disabled"));
			}
			case "count" -> setCount(sender, "players", args);
			case "mobs" -> setCount(sender, "mobs", args);
			case "items" -> setCount(sender, "items", args);
			case "blocks" -> setCount(sender, "blocks", args);
			case "storage" -> setCount(sender, "storage", args);
			case "radius" -> {
				if (args.length < 2) {
					sender.sendMessage("[AntiESP] Usage: /antiesp radius <1-64>");
					return true;
				}
				double blocks;
				try {
					blocks = Double.parseDouble(args[1]);
				} catch (NumberFormatException e) {
					sender.sendMessage("[AntiESP] radius must be a number from 1 to 64");
					return true;
				}
				if (!Double.isFinite(blocks) || blocks < 1.0 || blocks > 64.0) {
					sender.sendMessage("[AntiESP] radius must be 1-64");
					return true;
				}
				AntiEspConfig c = AntiEspPlugin.config();
				c.radius = blocks;
				c.sanitize();
				c.save();
				DecoyManager.respawnAll();
				sender.sendMessage("[AntiESP] radius = " + c.radius);
			}
			case "invisible" -> {
				if (!isOnOff(args)) {
					sender.sendMessage("[AntiESP] Usage: /antiesp invisible <on|off>");
					return true;
				}
				boolean invisible = args[1].equalsIgnoreCase("on");
				AntiEspConfig c = AntiEspPlugin.config();
				c.invisible = invisible;
				c.save();
				DecoyManager.respawnAll();
				sender.sendMessage("[AntiESP] invisible = " + invisible);
			}
			case "listed" -> {
				if (!isOnOff(args)) {
					sender.sendMessage("[AntiESP] Usage: /antiesp listed <on|off>");
					return true;
				}
				boolean listed = args[1].equalsIgnoreCase("on");
				AntiEspConfig c = AntiEspPlugin.config();
				c.listed = listed;
				c.save();
				DecoyManager.respawnAll();
				sender.sendMessage("[AntiESP] listed = " + listed);
			}
			case "feature" -> {
				if (args.length < 3) {
					sender.sendMessage("[AntiESP] Usage: /antiesp feature <players|mobs|items|blocks|storage> <on|off>");
					return true;
				}
				String feature = args[1].toLowerCase(Locale.ROOT);
				if (!FEATURES.contains(feature) || !args[2].equalsIgnoreCase("on") && !args[2].equalsIgnoreCase("off")) {
					sender.sendMessage("[AntiESP] Usage: /antiesp feature <players|mobs|items|blocks|storage> <on|off>");
					return true;
				}
				boolean on = args[2].equalsIgnoreCase("on");
				AntiEspConfig c = AntiEspPlugin.config();
				switch (feature) {
					case "players" -> c.playersEnabled = on;
					case "mobs" -> c.fakeMobsEnabled = on;
					case "items" -> c.fakeItemsEnabled = on;
					case "blocks" -> c.fakeBlocksEnabled = on;
					case "storage" -> c.fakeStorageEnabled = on;
					default -> {
					}
				}
				c.save();
				DecoyManager.respawnAll();
				sender.sendMessage("[AntiESP] feature " + feature + " = " + onOff(on));
			}
			case "reload" -> {
				AntiEspPlugin.reloadAntiEspConfig();
				DecoyManager.respawnAll();
				AntiEspConfig c = AntiEspPlugin.config();
				sender.sendMessage("[AntiESP] config reloaded: enabled=" + c.enabled + " radius=" + c.radius);
			}
			case "respawn" -> {
				DecoyManager.respawnAll();
				sender.sendMessage("[AntiESP] respawning decoys");
			}
			case "clear" -> {
				int removed = DecoyManager.clearAll();
				AntiEspConfig c = AntiEspPlugin.config();
				c.enabled = false;
				c.save();
				sender.sendMessage("[AntiESP] cleared " + removed + " decoys (disabled until re-enabled)");
			}
			default -> sender.sendMessage("[AntiESP] Unknown subcommand. " + USAGE);
		}
		return true;
	}

	private static void setCount(CommandSender sender, String kind, String[] args) {
		if (args.length < 2) {
			sender.sendMessage("[AntiESP] Usage: /antiesp " + kind + " <0-256>");
			return;
		}
		int n;
		try {
			n = Integer.parseInt(args[1]);
		} catch (NumberFormatException e) {
			sender.sendMessage("[AntiESP] " + kind + " must be a number from 0 to 256");
			return;
		}
		if (n < 0 || n > 256) {
			sender.sendMessage("[AntiESP] " + kind + " must be 0-256");
			return;
		}
		AntiEspConfig c = AntiEspPlugin.config();
		switch (kind) {
			case "mobs" -> c.fakeMobsPerPlayer = n;
			case "items" -> c.fakeItemsPerPlayer = n;
			case "blocks" -> c.fakeBlocksPerPlayer = n;
			case "storage" -> c.fakeStoragePerPlayer = n;
			default -> c.decoysPerPlayer = n;
		}
		c.sanitize();
		c.save();
		DecoyManager.respawnAll();
		sender.sendMessage("[AntiESP] " + kind + " per player = " + n);
	}

	private static boolean isOnOff(String[] args) {
		return args.length >= 2 && (args[1].equalsIgnoreCase("on") || args[1].equalsIgnoreCase("off"));
	}

	private static boolean hasAdmin(CommandSender sender) {
		return !(sender instanceof Player) || sender.hasPermission("antiesp.admin");
	}

	private static String onOff(boolean value) {
		return value ? "on" : "off";
	}

	@Override
	public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
		if (args.length == 1) {
			List<String> out = new ArrayList<>();
			for (String option : List.of("status", "toggle", "count", "mobs", "items", "blocks", "storage",
					"radius", "invisible", "listed", "feature", "reload", "respawn", "clear")) {
				if (option.startsWith(args[0].toLowerCase(Locale.ROOT))) {
					out.add(option);
				}
			}
			return out;
		}
		if (args.length == 2) {
			String first = args[0].toLowerCase(Locale.ROOT);
			if (first.equals("toggle") || first.equals("invisible") || first.equals("listed")) {
				return List.of("on", "off");
			}
			if (first.equals("feature")) {
				return FEATURES;
			}
		}
		if (args.length == 3 && args[0].equalsIgnoreCase("feature")) {
			return List.of("on", "off");
		}
		return List.of();
	}
}

package org.codersoft.antiesp;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class AntiEspCommands {
	private AntiEspCommands() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("antiesp")
				.then(Commands.literal("status").executes(ctx -> {
					AntiEspConfig c = AntiEsp.config();
					ServerPlayer player = ctx.getSource().getPlayer();
					String mine = player == null ? "" : " (you: " + DecoyManager.countFor(player) + ")";
					ctx.getSource().sendSuccess(() -> Component.literal(String.format(
							"[AntiESP] enabled=%s count=%d active=%d%s radius=%.1f invisible=%s listed=%s "
									+ "features[players=%s mobs=%s items=%s blocks=%s storage=%s] "
									+ "active[players=%d mobs=%d items=%d blocks=%d storage=%d]",
							c.enabled, c.decoysPerPlayer, DecoyManager.activeCount(), mine,
							c.radius, c.invisible, c.listed,
							onOff(c.playersEnabled), onOff(c.fakeMobsEnabled), onOff(c.fakeItemsEnabled),
							onOff(c.fakeBlocksEnabled), onOff(c.fakeStorageEnabled),
							DecoyManager.activePlayers(), DecoyManager.activeMobs(), DecoyManager.activeItems(),
							DecoyManager.activeBlocks(), DecoyManager.activeStorage())), false);
					return 1;
				}))
				.then(Commands.literal("toggle")
						.requires(Compat.gamemasterRequirement())
						.then(Commands.literal("on").executes(ctx -> setEnabled(ctx.getSource(), true)))
						.then(Commands.literal("off").executes(ctx -> setEnabled(ctx.getSource(), false))))
				.then(Commands.literal("count")
						.requires(Compat.gamemasterRequirement())
						.then(Commands.argument("n", Compat.integerArgument(0, 256)).executes(ctx ->
								setCount(ctx.getSource(), "players", Compat.getInteger(ctx, "n")))))
				.then(Commands.literal("mobs")
						.requires(Compat.gamemasterRequirement())
						.then(Commands.argument("n", Compat.integerArgument(0, 256)).executes(ctx ->
								setCount(ctx.getSource(), "mobs", Compat.getInteger(ctx, "n")))))
				.then(Commands.literal("items")
						.requires(Compat.gamemasterRequirement())
						.then(Commands.argument("n", Compat.integerArgument(0, 256)).executes(ctx ->
								setCount(ctx.getSource(), "items", Compat.getInteger(ctx, "n")))))
				.then(Commands.literal("blocks")
						.requires(Compat.gamemasterRequirement())
						.then(Commands.argument("n", Compat.integerArgument(0, 256)).executes(ctx ->
								setCount(ctx.getSource(), "blocks", Compat.getInteger(ctx, "n")))))
				.then(Commands.literal("storage")
						.requires(Compat.gamemasterRequirement())
						.then(Commands.argument("n", Compat.integerArgument(0, 256)).executes(ctx ->
								setCount(ctx.getSource(), "storage", Compat.getInteger(ctx, "n")))))
				.then(Commands.literal("radius")
						.requires(Compat.gamemasterRequirement())
						.then(Commands.argument("blocks", Compat.doubleArgument(1.0, 64.0)).executes(ctx -> {
							AntiEspConfig c = AntiEsp.config();
							c.radius = Compat.getDouble(ctx, "blocks");
							c.sanitize();
							c.save();
							DecoyManager.respawnAll(ctx.getSource().getServer());
							ctx.getSource().sendSuccess(() -> Component.literal("[AntiESP] radius = " + c.radius), false);
							return 1;
						})))
				.then(Commands.literal("invisible")
						.requires(Compat.gamemasterRequirement())
						.then(Commands.literal("on").executes(ctx -> setInvisible(ctx.getSource(), true)))
						.then(Commands.literal("off").executes(ctx -> setInvisible(ctx.getSource(), false))))
				.then(Commands.literal("listed")
						.requires(Compat.gamemasterRequirement())
						.then(Commands.literal("on").executes(ctx -> setListed(ctx.getSource(), true)))
						.then(Commands.literal("off").executes(ctx -> setListed(ctx.getSource(), false))))
				.then(Commands.literal("feature")
						.requires(Compat.gamemasterRequirement())
						.then(featureBranch("players"))
						.then(featureBranch("mobs"))
						.then(featureBranch("items"))
						.then(featureBranch("blocks"))
						.then(featureBranch("storage")))
				.then(Commands.literal("reload")
						.requires(Compat.gamemasterRequirement())
						.executes(ctx -> {
							AntiEsp.reloadConfig();
							DecoyManager.respawnAll(ctx.getSource().getServer());
							AntiEspConfig c = AntiEsp.config();
							ctx.getSource().sendSuccess(() -> Component.literal(
									"[AntiESP] config reloaded: enabled=" + c.enabled + " radius=" + c.radius), false);
							return 1;
						}))
				.then(Commands.literal("respawn")
						.requires(Compat.gamemasterRequirement())
						.executes(ctx -> {
							DecoyManager.respawnAll(ctx.getSource().getServer());
							ctx.getSource().sendSuccess(() -> Component.literal("[AntiESP] respawning decoys"), false);
							return 1;
						}))
				.then(Commands.literal("clear")
						.requires(Compat.gamemasterRequirement())
						.executes(ctx -> {
							MinecraftServer server = ctx.getSource().getServer();
							int removed = DecoyManager.clearAll(server);
							ctx.getSource().sendSuccess(() -> Component.literal("[AntiESP] cleared " + removed + " decoys (disabled until re-enabled)"), false);
							AntiEspConfig c = AntiEsp.config();
							c.enabled = false;
							c.save();
							return 1;
						})));
	}

	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> featureBranch(String feature) {
		return Commands.literal(feature)
				.then(Commands.literal("on").executes(ctx -> setFeature(ctx.getSource(), feature, true)))
				.then(Commands.literal("off").executes(ctx -> setFeature(ctx.getSource(), feature, false)));
	}

	private static int setEnabled(CommandSourceStack source, boolean enabled) {
		AntiEspConfig c = AntiEsp.config();
		c.enabled = enabled;
		c.save();
		if (!enabled) {
			DecoyManager.clearAll(source.getServer());
		}
		source.sendSuccess(() -> Component.literal("[AntiESP] " + (enabled ? "enabled" : "disabled")), false);
		return 1;
	}

	private static int setCount(CommandSourceStack source, String kind, int n) {
		AntiEspConfig c = AntiEsp.config();
		switch (kind) {
			case "mobs" -> c.fakeMobsPerPlayer = n;
			case "items" -> c.fakeItemsPerPlayer = n;
			case "blocks" -> c.fakeBlocksPerPlayer = n;
			case "storage" -> c.fakeStoragePerPlayer = n;
			default -> c.decoysPerPlayer = n;
		}
		c.sanitize();
		c.save();
		DecoyManager.respawnAll(source.getServer());
		source.sendSuccess(() -> Component.literal("[AntiESP] " + kind + " per player = " + n), false);
		return 1;
	}

	private static int setFeature(CommandSourceStack source, String feature, boolean on) {
		AntiEspConfig c = AntiEsp.config();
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
		DecoyManager.respawnAll(source.getServer());
		source.sendSuccess(() -> Component.literal("[AntiESP] feature " + feature + " = " + onOff(on)), false);
		return 1;
	}

	private static int setInvisible(CommandSourceStack source, boolean invisible) {
		AntiEspConfig c = AntiEsp.config();
		c.invisible = invisible;
		c.save();
		DecoyManager.respawnAll(source.getServer());
		source.sendSuccess(() -> Component.literal("[AntiESP] invisible = " + invisible), false);
		return 1;
	}

	private static int setListed(CommandSourceStack source, boolean listed) {
		AntiEspConfig c = AntiEsp.config();
		c.listed = listed;
		c.save();
		DecoyManager.respawnAll(source.getServer());
		source.sendSuccess(() -> Component.literal("[AntiESP] listed = " + listed), false);
		return 1;
	}

	private static String onOff(boolean value) {
		return value ? "on" : "off";
	}
}

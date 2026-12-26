package org.codersoft.antiesp;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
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
							"[AntiESP] enabled=%s count=%d active=%d%s radius=%.1f invisible=%s listed=%s",
							c.enabled, c.decoysPerPlayer, DecoyManager.activeCount(), mine,
							c.radius, c.invisible, c.listed)), false);
					return 1;
				}))
				.then(Commands.literal("toggle")
						.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(Commands.literal("on").executes(ctx -> setEnabled(ctx.getSource(), true)))
						.then(Commands.literal("off").executes(ctx -> setEnabled(ctx.getSource(), false))))
				.then(Commands.literal("count")
						.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(Commands.argument("n", IntegerArgumentType.integer(0, 128)).executes(ctx -> {
							AntiEspConfig c = AntiEsp.config();
							c.decoysPerPlayer = IntegerArgumentType.getInteger(ctx, "n");
							c.sanitize();
							c.save();
							DecoyManager.respawnAll(ctx.getSource().getServer());
							ctx.getSource().sendSuccess(() -> Component.literal("[AntiESP] decoys per player = " + c.decoysPerPlayer), false);
							return 1;
						})))
				.then(Commands.literal("radius")
						.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(Commands.argument("blocks", DoubleArgumentType.doubleArg(1.0, 64.0)).executes(ctx -> {
							AntiEspConfig c = AntiEsp.config();
							c.radius = DoubleArgumentType.getDouble(ctx, "blocks");
							c.sanitize();
							c.save();
							DecoyManager.respawnAll(ctx.getSource().getServer());
							ctx.getSource().sendSuccess(() -> Component.literal("[AntiESP] radius = " + c.radius), false);
							return 1;
						})))
				.then(Commands.literal("invisible")
						.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(Commands.literal("on").executes(ctx -> setInvisible(ctx.getSource(), true)))
						.then(Commands.literal("off").executes(ctx -> setInvisible(ctx.getSource(), false))))
				.then(Commands.literal("listed")
						.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(Commands.literal("on").executes(ctx -> setListed(ctx.getSource(), true)))
						.then(Commands.literal("off").executes(ctx -> setListed(ctx.getSource(), false))))
				.then(Commands.literal("respawn")
						.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.executes(ctx -> {
							DecoyManager.respawnAll(ctx.getSource().getServer());
							ctx.getSource().sendSuccess(() -> Component.literal("[AntiESP] respawning decoys"), false);
							return 1;
						}))
				.then(Commands.literal("clear")
						.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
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
}

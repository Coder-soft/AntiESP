package org.codersoft.antiesp.paper;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.logging.Level;

/**
 * Netty outbound handler installed at the tail of each player's connection
 * pipeline. It masks real ores/storage before packets are encoded and written.
 */
public final class PacketMaskHandler extends ChannelOutboundHandlerAdapter {
	private static final String HANDLER_NAME = "antiesp_packet_masker";
	private volatile BlockMasker.LevelContext context;
	private volatile ServerPlayer player;

	public PacketMaskHandler(ServerPlayer player, BlockMasker.LevelContext context) {
		this.player = player;
		this.context = context;
	}

	void update(ServerPlayer player, BlockMasker.LevelContext context) {
		this.player = player;
		this.context = context;
	}

	@Override
	public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
		if (msg instanceof Packet<?> packet) {
			BlockMasker.LevelContext current = this.context;
			ServerPlayer currentPlayer = this.player;
			Packet<?> masked;
			try {
				masked = BlockMasker.process(currentPlayer, current, packet);
			} catch (Throwable t) {
				masked = packet;
			}
			if (masked == null) {
				promise.setSuccess();
				return;
			}
			if (masked != packet) {
				ctx.write(masked, promise);
				return;
			}
		}
		ctx.write(msg, promise);
	}

	static void ensureAttached(ServerPlayer player) {
		if (player == null || player.hasDisconnected()) {
			return;
		}
		try {
			Channel channel = player.connection.connection.channel;
			if (channel == null) {
				return;
			}
			BlockMasker.LevelContext context = BlockMasker.LevelContext.of(player.level());
			ChannelPipeline pipeline = channel.pipeline();
			ChannelHandler existing = pipeline.get(HANDLER_NAME);
			if (existing instanceof PacketMaskHandler handler) {
				handler.update(player, context);
				return;
			}
			pipeline.addLast(HANDLER_NAME, new PacketMaskHandler(player, context));
		} catch (Throwable t) {
			AntiEspPlugin.LOGGER.log(Level.WARNING, "AntiESP: could not attach packet masker", t);
		}
	}

	static void updateContext(Player player) {
		if (player == null) {
			return;
		}
		try {
			ensureAttached(((CraftPlayer) player).getHandle());
		} catch (Throwable t) {
			AntiEspPlugin.LOGGER.log(Level.WARNING, "AntiESP: could not update packet masker context", t);
		}
	}

	static void attachAll() {
		for (Player player : new ArrayList<>(Bukkit.getOnlinePlayers())) {
			updateContext(player);
		}
	}

	static void detach(Player player) {
		if (player == null) {
			return;
		}
		try {
			ServerPlayer handle = ((CraftPlayer) player).getHandle();
			Channel channel = handle.connection.connection.channel;
			if (channel == null) {
				return;
			}
			ChannelPipeline pipeline = channel.pipeline();
			if (pipeline.get(HANDLER_NAME) != null) {
				pipeline.remove(HANDLER_NAME);
			}
		} catch (Throwable ignored) {
			// Connection may already be closed during quit.
		}
	}

	static void detachAll() {
		for (Player player : new ArrayList<>(Bukkit.getOnlinePlayers())) {
			detach(player);
		}
	}
}

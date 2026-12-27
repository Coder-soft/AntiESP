package org.codersoft.antiesp.mixin;

import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.codersoft.antiesp.BlockMasker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepts every outbound game packet on its way to a player connection so
 * real ores/storage can be masked out before the client ever sees them.
 */
@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class ServerCommonPacketListenerMixin {
	@Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V", at = @At("HEAD"), cancellable = true)
	private void antiesp$maskOutboundPacket(Packet<?> packet, ChannelFutureListener listener, CallbackInfo ci) {
		if (BlockMasker.isBypassing()) {
			return;
		}
		if (!((Object) this instanceof ServerGamePacketListenerImpl gameListener)) {
			return;
		}
		ServerPlayer player = gameListener.player;
		if (player == null) {
			return;
		}
		Packet<?> masked;
		try {
			masked = BlockMasker.process(player, packet);
		} catch (Throwable t) {
			return;
		}
		if (masked == packet) {
			return;
		}
		ci.cancel();
		if (masked == null) {
			return;
		}
		boolean previous = BlockMasker.setBypassing(true);
		try {
			((ServerCommonPacketListenerImpl) (Object) this).send(masked, listener);
		} finally {
			BlockMasker.setBypassing(previous);
		}
	}
}

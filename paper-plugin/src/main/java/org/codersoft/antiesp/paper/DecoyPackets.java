package org.codersoft.antiesp.paper;

import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerPlayer;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Marks decoy block/block-entity packets so the packet masker lets them through
 * unchanged even when their positions or block-entity types overlap real hidden
 * blocks. Identity-based so distinct packets with equal contents never collide.
 */
final class DecoyPackets {
	private static final int MAX_SIZE = 4096;
	private static final Map<Packet<?>, Boolean> MARKED = new IdentityHashMap<>();

	private DecoyPackets() {
	}

	static void mark(Packet<?> packet) {
		if (packet == null) {
			return;
		}
		synchronized (MARKED) {
			if (MARKED.size() >= MAX_SIZE) {
				MARKED.clear();
			}
			MARKED.put(packet, Boolean.TRUE);
		}
	}

	static boolean consume(Packet<?> packet) {
		if (packet == null) {
			return false;
		}
		synchronized (MARKED) {
			return MARKED.remove(packet) != null;
		}
	}

	static void send(ServerPlayer viewer, Packet<?> packet) {
		if (viewer == null || packet == null) {
			return;
		}
		mark(packet);
		viewer.connection.send(packet);
	}

	static void clear() {
		synchronized (MARKED) {
			MARKED.clear();
		}
	}
}

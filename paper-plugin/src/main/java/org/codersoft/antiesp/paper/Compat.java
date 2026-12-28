package org.codersoft.antiesp.paper;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.phys.Vec3;

/** Compatibility shims for the Paper/Leaf 1.21.11 plugin. */
final class Compat {
	private Compat() {
	}

	static void sendPositionSync(ServerPlayer viewer, int entityId, Vec3 pos, Vec3 delta, float yaw, float pitch,
			float headYaw, boolean onGround) {
		Packet<?> packet = new ClientboundEntityPositionSyncPacket(
				entityId,
				new PositionMoveRotation(pos, delta, yaw, pitch),
				onGround
		);
		DecoyPackets.mark(packet);
		viewer.connection.send(packet);
	}

	static boolean sendPosRot(ServerPlayer viewer, int entityId, Vec3 from, Vec3 to,
			float yaw, float pitch, boolean onGround) {
		long dx = Math.round((to.x - from.x) * 4096.0);
		long dy = Math.round((to.y - from.y) * 4096.0);
		long dz = Math.round((to.z - from.z) * 4096.0);
		if (dx < Short.MIN_VALUE || dx > Short.MAX_VALUE
				|| dy < Short.MIN_VALUE || dy > Short.MAX_VALUE
				|| dz < Short.MIN_VALUE || dz > Short.MAX_VALUE) {
			return false;
		}
		Packet<?> packet = new ClientboundMoveEntityPacket.PosRot(
				entityId, (short) dx, (short) dy, (short) dz,
				Mth.packDegrees(yaw), Mth.packDegrees(pitch), onGround
		);
		DecoyPackets.mark(packet);
		viewer.connection.send(packet);
		return true;
	}

	static void sendRot(ServerPlayer viewer, int entityId, float yaw, float pitch, boolean onGround) {
		Packet<?> packet = new ClientboundMoveEntityPacket.Rot(
				entityId, Mth.packDegrees(yaw), Mth.packDegrees(pitch), onGround
		);
		DecoyPackets.mark(packet);
		viewer.connection.send(packet);
	}
}

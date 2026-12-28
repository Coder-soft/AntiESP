package org.codersoft.antiesp;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/** Compatibility shims for Minecraft 1.21.11 and 26.1.x. */
final class Compat {
	private Compat() {
	}

	static EntityType<Player> playerType() {
		return EntityType.PLAYER;
	}

	static Predicate<CommandSourceStack> gamemasterRequirement() {
		return Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);
	}

	static ArgumentType<Integer> integerArgument(int min, int max) {
		return IntegerArgumentType.integer(min, max);
	}

	static int getInteger(CommandContext<?> ctx, String name) {
		return IntegerArgumentType.getInteger(ctx, name);
	}

	static ArgumentType<Double> doubleArgument(double min, double max) {
		return DoubleArgumentType.doubleArg(min, max);
	}

	static double getDouble(CommandContext<?> ctx, String name) {
		return DoubleArgumentType.getDouble(ctx, name);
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


	static ClientboundLevelChunkPacketData chunkData(ClientboundLevelChunkWithLightPacket packet) {
		return packet.getChunkData();
	}

	static void sendSwing(ServerPlayer viewer, Entity entity, boolean offHand) {
		Packet<?> packet = new ClientboundAnimatePacket(entity,
				offHand ? ClientboundAnimatePacket.SWING_OFF_HAND : ClientboundAnimatePacket.SWING_MAIN_HAND);
		DecoyPackets.mark(packet);
		viewer.connection.send(packet);
	}

	static int chunkX(ClientboundLevelChunkWithLightPacket packet) {
		return packet.getX();
	}

	static int chunkZ(ClientboundLevelChunkWithLightPacket packet) {
		return packet.getZ();
	}

	static int[] removeEntityIds(ClientboundRemoveEntitiesPacket packet) {
		return packet.getEntityIds().toIntArray();
	}

	static int chunkPosX(ChunkPos pos) {
		return chunkPosCoord(pos, "x", "x");
	}

	static int chunkPosZ(ChunkPos pos) {
		return chunkPosCoord(pos, "z", "z");
	}

	private static int chunkPosCoord(ChunkPos pos, String method, String field) {
		try {
			return (int) ChunkPos.class.getMethod(method).invoke(pos);
		} catch (Throwable ignored) {
		}
		try {
			return ChunkPos.class.getField(field).getInt(pos);
		} catch (Throwable ignored) {
			return 0;
		}
	}
}

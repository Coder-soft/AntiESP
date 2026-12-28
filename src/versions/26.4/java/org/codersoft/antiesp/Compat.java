package org.codersoft.antiesp;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.VecDelta;
import net.minecraft.network.protocol.game.VecDeltaCodec;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/** Compatibility shims for Minecraft 26.4.x. */
final class Compat {
	private Compat() {
	}

	static EntityType<Player> playerType() {
		return EntityTypes.PLAYER;
	}

	static Predicate<CommandSourceStack> gamemasterRequirement() {
		return Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);
	}

	static ArgumentType<Integer> integerArgument(int min, int max) {
		return IntegerArgument.integer(min, max);
	}

	static int getInteger(CommandContext<?> ctx, String name) {
		return IntegerArgument.getInteger(ctx, name);
	}

	static ArgumentType<Double> doubleArgument(double min, double max) {
		return DoubleArgument.doubleArg(min, max);
	}

	static double getDouble(CommandContext<?> ctx, String name) {
		return DoubleArgument.getDouble(ctx, name);
	}

	static void sendPositionSync(ServerPlayer viewer, int entityId, Vec3 pos, Vec3 delta, float yaw, float pitch,
			float headYaw, boolean onGround) {
		Packet<?> packet = new ClientboundEntityPositionSyncPacket(
				entityId,
				PositionPath.of(pos),
				yaw,
				pitch,
				headYaw,
				onGround
		);
		DecoyPackets.mark(packet);
		viewer.connection.send(packet);
	}

	static boolean sendPosRot(ServerPlayer viewer, int entityId, Vec3 from, Vec3 to,
			float yaw, float pitch, boolean onGround) {
		VecDeltaCodec codec = new VecDeltaCodec();
		codec.setBase(from);
		VecDelta delta = codec.tryEncode(to);
		if (delta == null) {
			return false;
		}
		Packet<?> packet = new ClientboundMoveEntityPacket.PosRot(
				entityId, delta, Mth.packDegrees(yaw), Mth.packDegrees(pitch), onGround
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
		return packet.chunkData();
	}

	static void sendSwing(ServerPlayer viewer, Entity entity, boolean offHand) {
		Packet<?> packet = new ClientboundSwingAnimationPacket(
				entity,
				offHand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND,
				SwingAnimation.DEFAULT
		);
		DecoyPackets.mark(packet);
		viewer.connection.send(packet);
	}

	static int chunkX(ClientboundLevelChunkWithLightPacket packet) {
		return packet.x();
	}

	static int chunkZ(ClientboundLevelChunkWithLightPacket packet) {
		return packet.z();
	}

	static int[] removeEntityIds(ClientboundRemoveEntitiesPacket packet) {
		return packet.entityIds().toIntArray();
	}

	static int chunkPosX(ChunkPos pos) {
		return pos.x();
	}

	static int chunkPosZ(ChunkPos pos) {
		return pos.z();
	}
}

package org.codersoft.antiesp;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.SwingAnimation;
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

	static void sendPositionSync(ServerPlayer viewer, int entityId, Vec3 pos, Vec3 delta, float yaw, float pitch) {
		viewer.connection.send(new ClientboundEntityPositionSyncPacket(
				entityId,
				PositionPath.of(pos),
				yaw,
				pitch,
				yaw,
				false
		));
	}


	static ClientboundLevelChunkPacketData chunkData(ClientboundLevelChunkWithLightPacket packet) {
		return packet.chunkData();
	}

	static void sendSwing(ServerPlayer viewer, Entity entity, boolean offHand) {
		viewer.connection.send(new ClientboundSwingAnimationPacket(
				entity,
				offHand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND,
				SwingAnimation.DEFAULT
		));
	}
}

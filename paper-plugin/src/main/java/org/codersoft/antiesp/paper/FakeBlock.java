package org.codersoft.antiesp.paper;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Random;

/**
 * A client-side block override (buried ore or storage block entity) for one viewer.
 * The original server-side block is untouched; only packets are sent to the viewer.
 */
public final class FakeBlock {
	public final BlockPos pos;
	private final BlockState originalState;
	private final BlockState fakeState;
	private final BlockEntityType<?> blockEntityType;
	private final CompoundTag blockEntityTag;
	private final int resendTicks;
	private final int lifetimeTicks;
	private int tickCounter;
	private boolean restored;

	public FakeBlock(BlockPos pos, BlockState originalState, BlockState fakeState,
			BlockEntityType<?> blockEntityType, CompoundTag blockEntityTag,
			int resendTicks, int lifetimeSeconds, Random random) {
		this.pos = pos;
		this.originalState = originalState;
		this.fakeState = fakeState;
		this.blockEntityType = blockEntityType;
		this.blockEntityTag = blockEntityTag;
		this.resendTicks = resendTicks;
		this.tickCounter = 0;
		this.lifetimeTicks = lifetimeSeconds > 0
				? (int) Math.min(Integer.MAX_VALUE, Math.max(20L,
						(long) ((lifetimeSeconds * 0.5 + random.nextDouble() * lifetimeSeconds) * 20.0)))
				: Integer.MAX_VALUE;
	}

	public void sendSpawn(ServerPlayer viewer) {
		if (viewer.hasDisconnected()) {
			return;
		}
		sendState(viewer);
	}

	private void sendState(ServerPlayer viewer) {
		ClientboundBlockUpdatePacket statePacket = new ClientboundBlockUpdatePacket(this.pos, this.fakeState);
		DecoyPackets.mark(statePacket);
		viewer.connection.send(statePacket);
		if (this.blockEntityType != null && this.blockEntityTag != null) {
			ClientboundBlockEntityDataPacket packet = DecoyUtil.blockEntityDataPacket(
					this.pos, this.blockEntityType, this.blockEntityTag);
			if (packet != null) {
				DecoyPackets.mark(packet);
				viewer.connection.send(packet);
			}
		}
	}

	public boolean isExpired() {
		return this.tickCounter >= this.lifetimeTicks;
	}

	public void tick(ServerPlayer viewer) {
		this.tickCounter++;
		if (this.resendTicks > 0 && this.tickCounter % this.resendTicks == 0) {
			sendState(viewer);
		}
	}

	public void restore(ServerPlayer viewer) {
		if (this.restored || viewer.hasDisconnected()) {
			this.restored = true;
			return;
		}
		this.restored = true;
		viewer.connection.send(new ClientboundBlockUpdatePacket(this.pos, this.originalState));
	}
}

package org.codersoft.antiesp.paper;

import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/** A fake client-side item entity, buried in a solid block so normal clients cannot see it. */
public final class FakeItem {
	private static final EntityDataAccessor<ItemStack> ITEM_DATA = resolveItemData();

	public final int entityId;
	public final UUID uuid;
	public final Vec3 pos;
	private final ItemStack stack;
	private final EntityType<?> type;
	private final int lifetimeTicks;
	private int tickCounter;

	@SuppressWarnings("unchecked")
	private static EntityDataAccessor<ItemStack> resolveItemData() {
		try {
			Field field = ItemEntity.class.getDeclaredField("DATA_ITEM");
			field.setAccessible(true);
			return (EntityDataAccessor<ItemStack>) field.get(null);
		} catch (ReflectiveOperationException e) {
			throw new ExceptionInInitializerError(e);
		}
	}

	public FakeItem(ServerPlayer viewer, int entityId, Random random, ItemStack stack, Vec3 pos, AntiEspConfig config) {
		this.entityId = entityId;
		this.uuid = UUID.randomUUID();
		this.stack = stack;
		this.pos = pos;
		this.type = DecoyUtil.itemEntityType();
		this.tickCounter = 0;
		this.lifetimeTicks = config.fakeItemLifetimeSeconds > 0
				? (int) Math.min(Integer.MAX_VALUE, Math.max(20L,
						(long) ((config.fakeItemLifetimeSeconds * 0.5 + random.nextDouble() * config.fakeItemLifetimeSeconds) * 20.0)))
				: Integer.MAX_VALUE;
		sendSpawn(viewer);
	}

	private void sendSpawn(ServerPlayer viewer) {
		DecoyPackets.send(viewer, new ClientboundAddEntityPacket(
				this.entityId, this.uuid, this.pos.x, this.pos.y, this.pos.z,
				0.0F, 0.0F, this.type, 0, Vec3.ZERO, 0.0
		));
		List<SynchedEntityData.DataValue<?>> data = List.of(
				SynchedEntityData.DataValue.create(Decoy.SHARED_FLAGS, (byte) 0),
				SynchedEntityData.DataValue.create(ITEM_DATA, this.stack)
		);
		DecoyPackets.send(viewer, new ClientboundSetEntityDataPacket(this.entityId, data));
	}

	public boolean isExpired() {
		return this.tickCounter >= this.lifetimeTicks;
	}

	public void tick(ServerPlayer viewer, AntiEspConfig config) {
		this.tickCounter++;
		if (config.fakeItemResendTicks > 0 && this.tickCounter % config.fakeItemResendTicks == 0) {
			DecoyPackets.send(viewer, new ClientboundRemoveEntitiesPacket(this.entityId));
			sendSpawn(viewer);
		}
	}

	public void remove(ServerPlayer viewer) {
		if (viewer.hasDisconnected()) {
			return;
		}
		DecoyPackets.send(viewer, new ClientboundRemoveEntitiesPacket(this.entityId));
	}
}

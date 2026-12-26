package org.codersoft.antiesp;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.network.syncher.SynchedEntityData;

/**
 * A throwaway Entity instance used only as a packet-construction handle (its id is
 * read by ClientboundRotateHeadPacket / ClientboundAnimatePacket). It is never added
 * to a level and never ticked.
 */
public final class DummyEntity extends Entity {
	public DummyEntity(ServerLevel level, int id) {
		super(EntityType.PLAYER, level);
		this.setId(id);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
	}

	@Override
	public boolean hurtServer(ServerLevel serverLevel, DamageSource damageSource, float f) {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput valueInput) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput valueOutput) {
	}
}

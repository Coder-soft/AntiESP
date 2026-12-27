package org.codersoft.antiesp.paper;

import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/** A fake client-side living mob, used to poison mob ESP/tracers. */
public final class FakeMob {
	public final int entityId;
	public final UUID uuid;
	private final EntityType<?> type;
	private final DummyEntity dummy;

	private final double baseRadius;
	private final double radiusAmp;
	private final double baseAngle;
	private final double angularSpeed;
	private final double baseHeight;
	private final double bobAmp;
	private final double bobFreq;
	private final double bobPhase;
	private final double phase;
	private final float basePitch;
	private final int lifetimeTicks;

	private Vec3 lastPos;
	private int tickCounter;

	public FakeMob(ServerPlayer viewer, ServerLevel level, int entityId, EntityType<?> type,
			Random random, AntiEspConfig config) {
		this.entityId = entityId;
		this.uuid = UUID.randomUUID();
		this.type = type;
		this.dummy = new DummyEntity(level, entityId);

		this.baseRadius = DecoyUtil.randomRange(random, config.mobMinRadius, config.mobRadius);
		double ampRoom = Math.max(0.0, config.mobRadius - this.baseRadius);
		this.radiusAmp = Math.min(config.mobOrbitRadiusAmplitude, ampRoom) * random.nextDouble();
		this.baseAngle = random.nextDouble() * Math.PI * 2.0;
		double speedFactor = 1.0 + (random.nextDouble() * 2.0 - 1.0) * config.mobOrbitSpeedVariance;
		double speed = config.mobOrbitSpeed * Math.max(0.05, speedFactor);
		this.angularSpeed = (random.nextBoolean() ? 1.0 : -1.0) * speed;
		this.baseHeight = DecoyUtil.randomRange(random, config.mobMinHeight, config.mobMaxHeight);
		this.bobAmp = config.mobBobAmplitude * random.nextDouble();
		this.bobFreq = config.mobBobFrequency;
		this.bobPhase = random.nextDouble() * Math.PI * 2.0;
		this.phase = random.nextDouble() * Math.PI * 2.0;
		this.basePitch = (float) (random.nextGaussian() * config.mobPitchJitter);
		this.tickCounter = 0;
		this.lifetimeTicks = config.mobLifetimeSeconds > 0
				? (int) Math.min(Integer.MAX_VALUE, Math.max(20L,
						(long) ((config.mobLifetimeSeconds * 0.5 + random.nextDouble() * config.mobLifetimeSeconds) * 20.0)))
				: Integer.MAX_VALUE;

		Vec3 pos = computePos(viewer);
		this.lastPos = pos;
		sendSpawn(viewer, config, pos);
	}

	private void sendSpawn(ServerPlayer viewer, AntiEspConfig config, Vec3 pos) {
		float yaw = computeYaw(viewer, pos);
		float pitch = computePitch(viewer, pos, config);
		viewer.connection.send(new ClientboundAddEntityPacket(
				this.entityId, this.uuid, pos.x, pos.y, pos.z,
				pitch, yaw, this.type, 0, Vec3.ZERO, yaw
		));
		List<SynchedEntityData.DataValue<?>> data = new ArrayList<>(2);
		byte flags = 0;
		if (config.mobInvisible) {
			flags |= 1 << 5;
		}
		data.add(SynchedEntityData.DataValue.create(Decoy.SHARED_FLAGS, flags));
		if (this.type.getCategory() != MobCategory.MISC) {
			data.add(SynchedEntityData.DataValue.create(LivingEntity.DATA_HEALTH_ID, config.mobHealth));
		}
		viewer.connection.send(new ClientboundSetEntityDataPacket(this.entityId, data));
	}

	public boolean isExpired() {
		return this.tickCounter >= this.lifetimeTicks;
	}

	public void tick(ServerPlayer viewer, ServerLevel level, AntiEspConfig config, Random random) {
		this.tickCounter++;
		if (this.tickCounter % config.mobUpdateIntervalTicks != 0) {
			return;
		}
		Vec3 pos = computePos(viewer);
		if (config.mobResendTicks > 0 && this.tickCounter % config.mobResendTicks == 0) {
			viewer.connection.send(new ClientboundRemoveEntitiesPacket(this.entityId));
			sendSpawn(viewer, config, pos);
			this.lastPos = pos;
			return;
		}
		Vec3 delta = pos.subtract(this.lastPos).scale(1.0 / config.mobUpdateIntervalTicks);
		float yaw = computeYaw(viewer, pos);
		float pitch = computePitch(viewer, pos, config);
		viewer.connection.send(new ClientboundEntityPositionSyncPacket(
				this.entityId,
				new PositionMoveRotation(pos, delta, yaw, pitch),
				false
		));
		viewer.connection.send(new ClientboundRotateHeadPacket(this.dummy, Mth.packDegrees(yaw)));
		this.lastPos = pos;
	}

	private Vec3 computePos(ServerPlayer viewer) {
		double t = this.tickCounter / 20.0;
		double angle = this.baseAngle + this.angularSpeed * t;
		double radius = this.baseRadius + this.radiusAmp * Math.sin(t * 0.3 + this.phase);
		double x = viewer.getX() + Math.cos(angle) * radius;
		double z = viewer.getZ() + Math.sin(angle) * radius;
		double y = viewer.getY() + this.baseHeight + this.bobAmp * Math.sin(t * this.bobFreq + this.bobPhase);
		return new Vec3(x, y, z);
	}

	private float computeYaw(ServerPlayer viewer, Vec3 pos) {
		double dx = viewer.getX() - pos.x;
		double dz = viewer.getZ() - pos.z;
		return (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
	}

	private float computePitch(ServerPlayer viewer, Vec3 pos, AntiEspConfig config) {
		double dx = viewer.getX() - pos.x;
		double dz = viewer.getZ() - pos.z;
		double dy = viewer.getEyeY() - (pos.y + 1.62);
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		float lookPitch = (float) Math.toDegrees(Math.atan2(-dy, Math.max(0.001, horizontal)));
		float pitch = lookPitch + this.basePitch;
		return Math.max(config.mobPitchMin, Math.min(config.mobPitchMax, pitch));
	}

	public void remove(ServerPlayer viewer) {
		if (viewer.hasDisconnected()) {
			return;
		}
		viewer.connection.send(new ClientboundRemoveEntitiesPacket(this.entityId));
	}
}

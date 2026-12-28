package org.codersoft.antiesp;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.codersoft.antiesp.mixin.EntityDataAccessors;
import org.codersoft.antiesp.mixin.LivingEntityDataAccessors;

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

	// Legacy orbit mode (mobWander=false)
	private final double baseRadius;
	private final double radiusAmp;
	private final double baseAngle;
	private final double angularSpeed;
	private final double baseHeight;
	private final double bobAmp;
	private final double bobFreq;
	private final double bobPhase;
	private final double phase;

	// Ground-anchored wander mode (mobWander=true)
	private final boolean wander;
	private final boolean flying;
	private final double anchorX;
	private final double anchorZ;
	private final double wanderRadius;
	private final double speed;
	private final double flyBaseY;
	private double x;
	private double y;
	private double z;
	private double targetX;
	private double targetZ;
	private int pauseTicks;
	private float yaw;
	private float pitch;

	private final float basePitch;
	private final int lifetimeTicks;

	private Vec3 lastPos;
	private float lastYaw;
	private float lastPitch;
	private float lastHeadYaw;
	private boolean lastOnGround;
	private boolean onGround;
	private int tickCounter;

	public FakeMob(ServerPlayer viewer, ServerLevel level, int entityId, EntityType<?> type,
			Random random, AntiEspConfig config) {
		this.entityId = entityId;
		this.uuid = UUID.randomUUID();
		this.type = type;
		this.dummy = new DummyEntity(level, entityId);
		this.wander = config.mobWander;
		this.flying = isFlyingType(type);

		this.baseRadius = DecoyUtil.randomRange(random, config.mobMinRadius, config.mobRadius);
		double ampRoom = Math.max(0.0, config.mobRadius - this.baseRadius);
		this.radiusAmp = Math.min(config.mobOrbitRadiusAmplitude, ampRoom) * random.nextDouble();
		this.baseAngle = random.nextDouble() * Math.PI * 2.0;
		double speedFactor = 1.0 + (random.nextDouble() * 2.0 - 1.0) * config.mobOrbitSpeedVariance;
		double orbitSpeed = config.mobOrbitSpeed * Math.max(0.05, speedFactor);
		this.angularSpeed = (random.nextBoolean() ? 1.0 : -1.0) * orbitSpeed;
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

		// Wander anchor: a plausible spawn point near the viewer, snapped to the
		// ground when possible so mobs do not float in mid-air or inside walls.
		double spawnAngle = random.nextDouble() * Math.PI * 2.0;
		double spawnRadius = DecoyUtil.randomRange(random, config.mobMinRadius, config.mobRadius);
		this.anchorX = viewer.getX() + Math.cos(spawnAngle) * spawnRadius;
		this.anchorZ = viewer.getZ() + Math.sin(spawnAngle) * spawnRadius;
		Double groundY = null;
		if (config.mobGroundSnap && !this.flying) {
			groundY = findSpawnGroundY(level, this.anchorX, this.anchorZ, viewer.getY(),
					config.mobMinHeight, config.mobMaxHeight);
		}
		this.flyBaseY = groundY != null
				? groundY
				: viewer.getY() + DecoyUtil.randomRange(random, config.mobMinHeight, config.mobMaxHeight);
		this.onGround = groundY != null;
		this.x = this.anchorX;
		this.y = this.flyBaseY;
		this.z = this.anchorZ;
		this.wanderRadius = config.mobWanderRadius;
		this.speed = config.mobWanderSpeed * Math.max(0.05, speedFactor);
		this.yaw = random.nextFloat() * 360.0F - 180.0F;
		this.pitch = clampPitch(this.basePitch, config);
		this.targetX = this.x;
		this.targetZ = this.z;
		this.pauseTicks = 0;
		if (this.wander) {
			chooseTarget(random, config);
		}

		Vec3 pos = computePos(viewer);
		this.lastPos = pos;
		sendSpawn(viewer, config, pos);
	}

	private void sendSpawn(ServerPlayer viewer, AntiEspConfig config, Vec3 pos) {
		float sendYaw = currentYaw(viewer, pos);
		float sendPitch = currentPitch(viewer, pos, config);
		DecoyPackets.send(viewer, new ClientboundAddEntityPacket(
				this.entityId, this.uuid, pos.x, pos.y, pos.z,
				sendPitch, sendYaw, this.type, 0, Vec3.ZERO, sendYaw
		));
		List<SynchedEntityData.DataValue<?>> data = new ArrayList<>(2);
		byte flags = 0;
		if (config.mobInvisible) {
			flags |= 1 << 5;
		}
		data.add(SynchedEntityData.DataValue.create(EntityDataAccessors.antiesp$sharedFlags(), flags));
		if (this.type.getCategory() != MobCategory.MISC) {
			data.add(SynchedEntityData.DataValue.create(LivingEntityDataAccessors.antiesp$health(), config.mobHealth));
		}
		DecoyPackets.send(viewer, new ClientboundSetEntityDataPacket(this.entityId, data));
		if (this.type.getCategory() != MobCategory.MISC) {
			DecoyUtil.sendAttributes(viewer, this.entityId,
					DecoyUtil.mobAttributes(this.type, config.mobHealth));
		}
		this.lastPos = pos;
		this.lastYaw = sendYaw;
		this.lastPitch = sendPitch;
		this.lastHeadYaw = sendYaw;
		this.lastOnGround = this.onGround;
	}

	public boolean isExpired() {
		return this.tickCounter >= this.lifetimeTicks;
	}

	public Vec3 position(ServerPlayer viewer) {
		return computePos(viewer);
	}

	public void tick(ServerPlayer viewer, ServerLevel level, AntiEspConfig config, Random random) {
		this.tickCounter++;
		if (this.wander) {
			updateWander(level, config, random);
		}
		if (this.tickCounter % config.mobUpdateIntervalTicks != 0) {
			return;
		}
		Vec3 pos = computePos(viewer);
		if (config.mobResendTicks > 0 && this.tickCounter % config.mobResendTicks == 0) {
			DecoyPackets.send(viewer, new ClientboundRemoveEntitiesPacket(this.entityId));
			sendSpawn(viewer, config, pos);
			this.lastPos = pos;
			return;
		}
		float sendYaw = currentYaw(viewer, pos);
		float sendPitch = currentPitch(viewer, pos, config);
		boolean ground = this.wander && this.onGround;
		if (!this.wander) {
			Vec3 delta = pos.subtract(this.lastPos).scale(1.0 / config.mobUpdateIntervalTicks);
			Compat.sendPositionSync(viewer, this.entityId, pos, delta, sendYaw, sendPitch, sendYaw, false);
		} else {
			boolean forceSync = ground != this.lastOnGround || this.tickCounter % 400 == 0;
			if (forceSync) {
				Vec3 delta = pos.subtract(this.lastPos).scale(1.0 / config.mobUpdateIntervalTicks);
				Compat.sendPositionSync(viewer, this.entityId, pos, delta, sendYaw, sendPitch, sendYaw, ground);
			} else if (pos.distanceToSqr(this.lastPos) > 1.0e-7) {
				if (!Compat.sendPosRot(viewer, this.entityId, this.lastPos, pos, sendYaw, sendPitch, ground)) {
					Vec3 delta = pos.subtract(this.lastPos).scale(1.0 / config.mobUpdateIntervalTicks);
					Compat.sendPositionSync(viewer, this.entityId, pos, delta, sendYaw, sendPitch, sendYaw, ground);
				}
			} else if (Mth.packDegrees(this.lastYaw) != Mth.packDegrees(sendYaw)
					|| Mth.packDegrees(this.lastPitch) != Mth.packDegrees(sendPitch)) {
				Compat.sendRot(viewer, this.entityId, sendYaw, sendPitch, ground);
			}
		}
		sendRotateHead(viewer, sendYaw);
		this.lastPos = pos;
		this.lastYaw = sendYaw;
		this.lastPitch = sendPitch;
		this.lastHeadYaw = sendYaw;
		this.lastOnGround = ground;
	}

	private void sendRotateHead(ServerPlayer viewer, float headYaw) {
		byte packed = Mth.packDegrees(headYaw);
		if (packed != Mth.packDegrees(this.lastHeadYaw)) {
			DecoyPackets.send(viewer, new ClientboundRotateHeadPacket(this.dummy, packed));
		}
	}

	private void updateWander(ServerLevel level, AntiEspConfig config, Random random) {
		if (this.pauseTicks > 0) {
			this.pauseTicks--;
			if (this.pauseTicks % 10 == 0) {
				this.yaw += (random.nextFloat() - 0.5F) * 12.0F;
			}
			this.pitch = clampPitch(this.basePitch, config);
			if (this.flying) {
				this.y = this.flyBaseY + this.bobAmp
						* Math.sin((this.tickCounter / 20.0) * this.bobFreq + this.bobPhase);
			}
			return;
		}

		double dx = this.targetX - this.x;
		double dz = this.targetZ - this.z;
		double dist = Math.sqrt(dx * dx + dz * dz);
		if (dist < 0.25) {
			if (random.nextDouble() < config.mobPauseChance) {
				this.pauseTicks = DecoyUtil.randomRangeInt(random, config.mobPauseMinTicks, config.mobPauseMaxTicks);
			}
			chooseTarget(random, config);
			return;
		}

		double step = Math.min(dist, Math.max(0.005, this.speed));
		double nx = this.x + (dx / dist) * step;
		double nz = this.z + (dz / dist) * step;
		if (!this.flying && config.mobGroundSnap) {
			Double groundY = findStepGroundY(level, nx, nz, this.y);
			if (groundY == null || Math.abs(groundY - this.y) > 1.5) {
				chooseTarget(random, config);
				return;
			}
			this.y = groundY;
			this.onGround = true;
		} else if (this.flying) {
			this.y = this.flyBaseY + this.bobAmp
					* Math.sin((this.tickCounter / 20.0) * this.bobFreq + this.bobPhase);
			this.onGround = false;
		} else {
			this.onGround = false;
		}
		this.x = nx;
		this.z = nz;
		this.yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
		this.pitch = clampPitch(this.basePitch, config);
	}

	private void chooseTarget(Random random, AntiEspConfig config) {
		for (int attempt = 0; attempt < 8; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2.0;
			double radius = this.wanderRadius * Math.sqrt(random.nextDouble());
			double tx = this.anchorX + Math.cos(angle) * radius;
			double tz = this.anchorZ + Math.sin(angle) * radius;
			if (Math.hypot(tx - this.x, tz - this.z) > 1.0) {
				this.targetX = tx;
				this.targetZ = tz;
				return;
			}
		}
		this.targetX = this.anchorX;
		this.targetZ = this.anchorZ;
	}

	private Vec3 computePos(ServerPlayer viewer) {
		if (this.wander) {
			return new Vec3(this.x, this.y, this.z);
		}
		double t = this.tickCounter / 20.0;
		double angle = this.baseAngle + this.angularSpeed * t;
		double radius = this.baseRadius + this.radiusAmp * Math.sin(t * 0.3 + this.phase);
		double x = viewer.getX() + Math.cos(angle) * radius;
		double z = viewer.getZ() + Math.sin(angle) * radius;
		double y = viewer.getY() + this.baseHeight + this.bobAmp * Math.sin(t * this.bobFreq + this.bobPhase);
		return new Vec3(x, y, z);
	}

	private float currentYaw(ServerPlayer viewer, Vec3 pos) {
		if (this.wander) {
			return this.yaw;
		}
		return computeYaw(viewer, pos);
	}

	private float currentPitch(ServerPlayer viewer, Vec3 pos, AntiEspConfig config) {
		if (this.wander) {
			return clampPitch(this.pitch, config);
		}
		return computePitch(viewer, pos, config);
	}

	private static float clampPitch(float value, AntiEspConfig config) {
		return Math.max(config.mobPitchMin, Math.min(config.mobPitchMax, value));
	}

	private static Double findSpawnGroundY(ServerLevel level, double x, double z, double viewerY,
			double minHeight, double maxHeight) {
		int bx = Mth.floor(x);
		int bz = Mth.floor(z);
		int minY = Mth.floor(viewerY + Math.min(minHeight, maxHeight));
		int maxY = Mth.floor(viewerY + Math.max(minHeight, maxHeight));
		for (int by = maxY; by >= minY; by--) {
			BlockPos pos = new BlockPos(bx, by, bz);
			if (!level.isLoaded(pos)) {
				continue;
			}
			if (isGround(level, pos)) {
				return (double) (by + 1);
			}
		}
		return null;
	}

	private static Double findStepGroundY(ServerLevel level, double x, double z, double currentY) {
		int bx = Mth.floor(x);
		int bz = Mth.floor(z);
		int top = Mth.floor(currentY + 2.0);
		int bottom = Mth.floor(currentY - 3.0);
		for (int by = top; by >= bottom; by--) {
			BlockPos pos = new BlockPos(bx, by, bz);
			if (!level.isLoaded(pos)) {
				return null;
			}
			if (isGround(level, pos)) {
				return (double) (by + 1);
			}
		}
		return null;
	}

	private static boolean isGround(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (!state.isSolidRender()) {
			return false;
		}
		BlockPos up1 = pos.above();
		BlockPos up2 = up1.above();
		return level.getBlockState(up1).isAir() && level.getBlockState(up2).isAir();
	}

	private static boolean isFlyingType(EntityType<?> type) {
		Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
		if (id == null) {
			return false;
		}
		return switch (id.getPath()) {
			case "blaze", "ghast", "phantom", "breeze", "vex", "allay", "bat", "bee", "parrot" -> true;
			default -> false;
		};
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
		DecoyPackets.send(viewer, new ClientboundRemoveEntitiesPacket(this.entityId));
	}
}

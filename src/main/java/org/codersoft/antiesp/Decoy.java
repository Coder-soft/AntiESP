package org.codersoft.antiesp;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.codersoft.antiesp.mixin.AvatarDataAccessors;
import org.codersoft.antiesp.mixin.EntityDataAccessors;
import org.codersoft.antiesp.mixin.LivingEntityDataAccessors;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * One fake client-side RemotePlayer that only a single viewer can see.
 *
 * <p>It is a real protocol player: PlayerInfoUpdate(ADD_PLAYER) -> AddEntity(PLAYER) ->
 * SetEntityData -> UpdateAttributes. The client therefore constructs a RemotePlayer
 * (instanceof Player), which is exactly what player ESP mods filter for. The default
 * invisibility shared flag keeps it completely hidden from normal clients, while the
 * vanilla glowing outline path still renders it for ESP mods that force
 * Entity#isCurrentlyGlowing.
 */
public final class Decoy {
	public static final class OrbitSpec {
		final double baseRadius;
		final double radiusAmp;
		final double radiusFreq;
		final double baseAngle;
		final double angularSpeed;
		final double baseHeight;
		final double bobAmp;
		final double bobFreq;
		final double bobPhase;
		final double phase;

		OrbitSpec(double baseRadius, double radiusAmp, double radiusFreq, double baseAngle,
				double angularSpeed, double baseHeight, double bobAmp, double bobFreq,
				double bobPhase, double phase) {
			this.baseRadius = baseRadius;
			this.radiusAmp = radiusAmp;
			this.radiusFreq = radiusFreq;
			this.baseAngle = baseAngle;
			this.angularSpeed = angularSpeed;
			this.baseHeight = baseHeight;
			this.bobAmp = bobAmp;
			this.bobFreq = bobFreq;
			this.bobPhase = bobPhase;
			this.phase = phase;
		}
	}

	public final int entityId;
	public final UUID uuid;
	public final String name;
	public final GameProfile profile;
	private final DummyEntity dummy;
	private final OrbitSpec orbit;
	private final double tangentOffset;
	private final double heightOffset;
	private final double radialOffset;

	// Ground-anchored wander mode (playerWander=true)
	private final boolean wander;
	private final boolean groundSnap;
	private final double anchorX;
	private final double anchorZ;
	private final double wanderRadius;
	private final double speed;
	private double x;
	private double y;
	private double z;
	private double targetX;
	private double targetZ;
	private int pauseTicks;
	private float yaw;
	private float headYaw;
	private float pitch;
	private boolean onGround;

	private Vec3 lastPos;
	private float lastYaw;
	private float lastPitch;
	private float lastHeadYaw;
	private boolean lastOnGround;
	private int tickCounter;
	private int nextActionTick;
	private int nextCrouchTick;
	private boolean crouching;
	private final int lifetimeTicks;
	private final byte modelParts;
	private final float basePitch;

	public Decoy(ServerPlayer viewer, ServerLevel level, int entityId, Random random, AntiEspConfig config) {
		this(viewer, level, entityId, random, config, createOrbit(random, config), 0.0, 0.0, 0.0);
	}

	public Decoy(ServerPlayer viewer, ServerLevel level, int entityId, Random random, AntiEspConfig config,
			OrbitSpec orbit, double tangentOffset, double heightOffset, double radialOffset) {
		this.entityId = entityId;
		this.uuid = UUID.randomUUID();
		this.name = DecoyManager.nextName(random, config);
		this.profile = DecoyUtil.createProfile(this.uuid, this.name, config, random);
		this.dummy = new DummyEntity(level, entityId);
		this.orbit = orbit;
		this.tangentOffset = tangentOffset;
		this.heightOffset = heightOffset;
		this.radialOffset = radialOffset;

		int minParts = config.skinPartsMin;
		int maxParts = Math.max(minParts, config.skinPartsMax);
		int randomParts = maxParts > minParts ? minParts + random.nextInt(maxParts - minParts + 1) : minParts;
		this.modelParts = (byte) ((randomParts | config.skinPartsRequiredMask) & 0x7f);
		this.basePitch = (float) (random.nextGaussian() * config.pitchJitter);
		this.crouching = random.nextDouble() < config.crouchChance;
		this.tickCounter = 0;
		this.nextActionTick = DecoyUtil.randomRangeInt(random, config.actionIntervalMinTicks, config.actionIntervalMaxTicks);
		this.nextCrouchTick = DecoyUtil.randomRangeInt(random, config.crouchToggleMinTicks, config.crouchToggleMaxTicks);
		this.lifetimeTicks = config.decoyLifetimeSeconds > 0
				? (int) Math.min(Integer.MAX_VALUE, Math.max(20L,
						(long) ((config.decoyLifetimeSeconds * 0.5 + random.nextDouble() * config.decoyLifetimeSeconds) * 20.0)))
				: Integer.MAX_VALUE;

		this.wander = config.playerWander;
		this.groundSnap = config.playerGroundSnap;
		double angle = orbit.baseAngle;
		double radius = orbit.baseRadius + radialOffset + orbit.radiusAmp * Math.sin(orbit.phase);
		double radialX = Math.cos(angle);
		double radialZ = Math.sin(angle);
		this.anchorX = viewer.getX() + radialX * radius + (-radialZ) * tangentOffset;
		this.anchorZ = viewer.getZ() + radialZ * radius + radialX * tangentOffset;
		double desiredY = viewer.getY() + orbit.baseHeight + heightOffset
				+ orbit.bobAmp * Math.sin(orbit.bobPhase);
		Double groundY = null;
		if (this.groundSnap) {
			groundY = DecoyUtil.findPlayerSpawnGroundY(level, this.anchorX, this.anchorZ,
					viewer.getY(), config.minHeight, config.maxHeight);
		}
		this.x = this.anchorX;
		this.z = this.anchorZ;
		this.y = groundY != null ? groundY : desiredY;
		this.onGround = groundY != null;
		this.wanderRadius = config.playerWanderRadius;
		double speedFactor = 0.8 + random.nextDouble() * 0.4;
		this.speed = config.playerWanderSpeed * speedFactor;
		this.yaw = random.nextFloat() * 360.0F - 180.0F;
		this.headYaw = this.yaw;
		this.pitch = clampPitch(this.basePitch, config);
		this.targetX = this.x;
		this.targetZ = this.z;
		this.pauseTicks = 0;
		if (this.wander) {
			chooseTarget(random, config);
		}

		int latency = DecoyUtil.randomRangeInt(random, config.latencyMin, config.latencyMax);
		net.minecraft.world.level.GameType gameType = random.nextDouble() < config.adventureChance
				? net.minecraft.world.level.GameType.ADVENTURE
				: net.minecraft.world.level.GameType.SURVIVAL;

		// 1. Player info entry MUST arrive before AddEntity; otherwise the client drops
		// the spawn ("Server attempted to add player prior to sending player info").
		ClientboundPlayerInfoUpdatePacket.Entry entry = new ClientboundPlayerInfoUpdatePacket.Entry(
				this.uuid,
				this.profile,
				config.listed,
				latency,
				gameType,
				null,
				random.nextBoolean(),
				random.nextInt(1000),
				null
		);
		EnumSet<ClientboundPlayerInfoUpdatePacket.Action> actions = EnumSet.of(
				ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER,
				ClientboundPlayerInfoUpdatePacket.Action.INITIALIZE_CHAT,
				ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE,
				ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED,
				ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY,
				ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME,
				ClientboundPlayerInfoUpdatePacket.Action.UPDATE_HAT,
				ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LIST_ORDER
		);
		DecoyPackets.send(viewer, createInfoPacket(level, actions, List.of(entry)));

		Vec3 pos = computePos(viewer);
		float bodyYaw = computeYaw(viewer, pos);
		float pitchValue = computePitch(viewer, pos, config);
		float head = computeHeadYaw(bodyYaw);
		this.lastPos = pos;
		this.lastYaw = bodyYaw;
		this.lastPitch = pitchValue;
		this.lastHeadYaw = head;
		this.lastOnGround = currentOnGround();

		// 2. Spawn as EntityType.PLAYER -> client creates RemotePlayer from the profile.
		DecoyPackets.send(viewer, new ClientboundAddEntityPacket(
				this.entityId, this.uuid, pos.x, pos.y, pos.z,
				pitchValue, bodyYaw, Compat.playerType(), 0, Vec3.ZERO, head
		));

		// 3. Metadata: invisible (hidden to normal clients), full health, random skin
		// parts/crouch. Full health and model parts defeat naive metadata filters.
		DecoyPackets.send(viewer, new ClientboundSetEntityDataPacket(this.entityId,
				buildMetadata(config, this.crouching, this.modelParts)));

		// 4. Attributes, matching the vanilla pairing order for living entities.
		DecoyUtil.sendAttributes(viewer, this.entityId, DecoyUtil.playerAttributes(config.playerHealth));
	}

	public static OrbitSpec createOrbit(Random random, AntiEspConfig config) {
		double radius = chooseRadius(random, config);
		double ampRoom = Math.max(0.0, config.radius - radius);
		double radiusAmp = Math.min(config.orbitRadiusAmplitude, ampRoom) * random.nextDouble();
		double radiusFreq = DecoyUtil.randomRange(random, config.orbitRadiusFrequencyMin, config.orbitRadiusFrequencyMax);
		double baseAngle = random.nextDouble() * Math.PI * 2.0;
		double speedFactor = 1.0 + (random.nextDouble() * 2.0 - 1.0) * config.orbitSpeedVariance;
		double speed = config.orbitSpeed * Math.max(0.05, speedFactor);
		double angularSpeed = (random.nextBoolean() ? 1.0 : -1.0) * speed;
		double baseHeight = DecoyUtil.randomRange(random, config.minHeight, config.maxHeight);
		double bobAmp = DecoyUtil.randomRange(random, config.bobAmplitudeMin, config.bobAmplitudeMax);
		double bobFreq = DecoyUtil.randomRange(random, config.bobFrequencyMin, config.bobFrequencyMax);
		double bobPhase = random.nextDouble() * Math.PI * 2.0;
		double phase = random.nextDouble() * Math.PI * 2.0;
		if (config.stationaryChance > 0.0 && random.nextDouble() < config.stationaryChance) {
			// Stationary decoys stay near their spawn spot: no orbit, only a small
			// optional radial drift (bounded by stationaryDriftRadius) and a reduced bob.
			angularSpeed = 0.0;
			radiusAmp = Math.min(ampRoom, config.stationaryDriftRadius * random.nextDouble());
			bobAmp = Math.min(config.bobAmplitudeMax, config.stationaryDriftRadius * 0.5) * random.nextDouble();
		}
		return new OrbitSpec(radius, radiusAmp, radiusFreq, baseAngle, angularSpeed, baseHeight,
				bobAmp, bobFreq, bobPhase, phase);
	}

	private static double chooseRadius(Random random, AntiEspConfig config) {
		double min = Math.min(config.minRadius, config.radius);
		double nearEnd = Math.max(min, Math.min(config.nearRadius, config.radius));
		double farStart = Math.max(nearEnd, Math.min(config.farRadius, config.radius));
		double wNear = Math.max(0.0, config.nearWeight);
		double wMid = Math.max(0.0, config.midWeight);
		double wFar = Math.max(0.0, config.farWeight);
		double total = wNear + wMid + wFar;
		if (total <= 0.0) {
			return DecoyUtil.randomRange(random, min, config.radius);
		}
		double pick = random.nextDouble() * total;
		double lo;
		double hi;
		if (pick < wNear) {
			lo = min;
			hi = nearEnd;
		} else if (pick < wNear + wMid) {
			lo = nearEnd;
			hi = farStart;
		} else {
			lo = farStart;
			hi = config.radius;
		}
		if (hi <= lo) {
			return DecoyUtil.randomRange(random, min, config.radius);
		}
		return lo + random.nextDouble() * (hi - lo);
	}

	private static List<SynchedEntityData.DataValue<?>> buildMetadata(AntiEspConfig config, boolean crouching, byte modelParts) {
		List<SynchedEntityData.DataValue<?>> data = new ArrayList<>(3);
		byte flags = buildFlags(config.invisible, crouching);
		data.add(SynchedEntityData.DataValue.create(EntityDataAccessors.antiesp$sharedFlags(), flags));
		data.add(SynchedEntityData.DataValue.create(LivingEntityDataAccessors.antiesp$health(), config.playerHealth));
		data.add(SynchedEntityData.DataValue.create(AvatarDataAccessors.antiesp$modelCustomisation(), modelParts));
		return data;
	}

	private static byte buildFlags(boolean invisible, boolean crouching) {
		byte flags = 0;
		if (invisible) {
			flags |= 1 << 5; // Entity#setInvisible
		}
		if (crouching) {
			flags |= 1 << 1; // Entity#setShiftKeyDown
		}
		return flags;
	}

	public GameProfile profile() {
		return this.profile;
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

		if (this.tickCounter % config.updateIntervalTicks != 0) {
			return;
		}

		Vec3 pos = computePos(viewer);
		float bodyYaw = computeYaw(viewer, pos);
		float pitchValue = computePitch(viewer, pos, config);
		float head = computeHeadYaw(bodyYaw);
		boolean ground = currentOnGround();

		if (!this.wander) {
			Vec3 delta = pos.subtract(this.lastPos).scale(1.0 / config.updateIntervalTicks);
			Compat.sendPositionSync(viewer, this.entityId, pos, delta, bodyYaw, pitchValue, head, false);
			sendRotateHead(viewer, head);
		} else {
			boolean forceSync = ground != this.lastOnGround || this.tickCounter % 400 == 0;
			if (forceSync) {
				Vec3 delta = pos.subtract(this.lastPos).scale(1.0 / config.updateIntervalTicks);
				Compat.sendPositionSync(viewer, this.entityId, pos, delta, bodyYaw, pitchValue, head, ground);
			} else if (pos.distanceToSqr(this.lastPos) > 1.0e-7) {
				if (!Compat.sendPosRot(viewer, this.entityId, this.lastPos, pos, bodyYaw, pitchValue, ground)) {
					Vec3 delta = pos.subtract(this.lastPos).scale(1.0 / config.updateIntervalTicks);
					Compat.sendPositionSync(viewer, this.entityId, pos, delta, bodyYaw, pitchValue, head, ground);
				}
			} else if (Mth.packDegrees(this.lastYaw) != Mth.packDegrees(bodyYaw)
					|| Mth.packDegrees(this.lastPitch) != Mth.packDegrees(pitchValue)) {
				Compat.sendRot(viewer, this.entityId, bodyYaw, pitchValue, ground);
			}
			sendRotateHead(viewer, head);
		}
		this.lastPos = pos;
		this.lastYaw = bodyYaw;
		this.lastPitch = pitchValue;
		this.lastHeadYaw = head;
		this.lastOnGround = ground;

		if (this.tickCounter >= this.nextCrouchTick) {
			this.crouching = !this.crouching;
			this.nextCrouchTick = this.tickCounter + DecoyUtil.randomRangeInt(random,
					config.crouchToggleMinTicks, config.crouchToggleMaxTicks);
			byte flags = buildFlags(config.invisible, this.crouching);
			DecoyPackets.send(viewer, new ClientboundSetEntityDataPacket(this.entityId,
					List.of(SynchedEntityData.DataValue.create(EntityDataAccessors.antiesp$sharedFlags(), flags))));
		}

		if (this.tickCounter >= this.nextActionTick) {
			this.nextActionTick = this.tickCounter + DecoyUtil.randomRangeInt(random,
					config.actionIntervalMinTicks, config.actionIntervalMaxTicks);
			Compat.sendSwing(viewer, this.dummy, random.nextDouble() < config.offhandSwingChance);
		}
	}

	private void updateWander(ServerLevel level, AntiEspConfig config, Random random) {
		if (this.pauseTicks > 0) {
			this.pauseTicks--;
			if (this.pauseTicks % 10 == 0) {
				// Idle look-around while the body remains stationary.
				this.headYaw = wrapDegrees(this.headYaw + (random.nextFloat() - 0.5F) * 30.0F);
				this.pitch = clampPitch(this.basePitch + (random.nextFloat() - 0.5F) * 10.0F, config);
			}
			return;
		}

		double dx = this.targetX - this.x;
		double dz = this.targetZ - this.z;
		double dist = Math.sqrt(dx * dx + dz * dz);
		if (dist < 0.25) {
			if (random.nextDouble() < config.playerPauseChance) {
				this.pauseTicks = DecoyUtil.randomRangeInt(random,
						config.playerPauseMinTicks, config.playerPauseMaxTicks);
			}
			chooseTarget(random, config);
			return;
		}

		double step = Math.min(dist, Math.max(0.005, this.speed));
		double nx = this.x + (dx / dist) * step;
		double nz = this.z + (dz / dist) * step;
		if (this.groundSnap) {
			Double groundY = DecoyUtil.findStepGroundY(level, nx, nz, this.y, 1.05);
			if (groundY == null || Math.abs(groundY - this.y) > 1.05) {
				chooseTarget(random, config);
				return;
			}
			this.y = groundY;
			this.onGround = true;
		} else {
			this.onGround = false;
		}
		this.x = nx;
		this.z = nz;
		this.yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
		this.headYaw = this.yaw;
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
		double angle = this.orbit.baseAngle + this.orbit.angularSpeed * t;
		double radius = this.orbit.baseRadius + this.radialOffset
				+ this.orbit.radiusAmp * Math.sin(t * this.orbit.radiusFreq + this.orbit.phase);
		double radialX = Math.cos(angle);
		double radialZ = Math.sin(angle);
		double x = viewer.getX() + radialX * radius + (-radialZ) * this.tangentOffset;
		double z = viewer.getZ() + radialZ * radius + radialX * this.tangentOffset;
		double y = viewer.getY() + this.orbit.baseHeight + this.heightOffset
				+ this.orbit.bobAmp * Math.sin(t * this.orbit.bobFreq + this.orbit.bobPhase);
		return new Vec3(x, y, z);
	}

	private float computeYaw(ServerPlayer viewer, Vec3 pos) {
		if (this.wander) {
			return this.yaw;
		}
		double dx = viewer.getX() - pos.x;
		double dz = viewer.getZ() - pos.z;
		return (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
	}

	private float computePitch(ServerPlayer viewer, Vec3 pos, AntiEspConfig config) {
		if (this.wander) {
			return clampPitch(this.pitch, config);
		}
		double dx = viewer.getX() - pos.x;
		double dz = viewer.getZ() - pos.z;
		double dy = viewer.getEyeY() - (pos.y + 1.62);
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		float lookPitch = (float) Math.toDegrees(Math.atan2(-dy, Math.max(0.001, horizontal)));
		float pitchValue = lookPitch + this.basePitch;
		return Math.max(config.pitchMin, Math.min(config.pitchMax, pitchValue));
	}

	private float computeHeadYaw(float bodyYaw) {
		return this.wander ? this.headYaw : bodyYaw;
	}

	private boolean currentOnGround() {
		return this.wander && this.onGround;
	}

	private static float clampPitch(float value, AntiEspConfig config) {
		return Math.max(config.pitchMin, Math.min(config.pitchMax, value));
	}

	private static float wrapDegrees(float value) {
		value %= 360.0F;
		if (value >= 180.0F) {
			value -= 360.0F;
		}
		if (value < -180.0F) {
			value += 360.0F;
		}
		return value;
	}

	private void sendRotateHead(ServerPlayer viewer, float head) {
		byte packed = Mth.packDegrees(head);
		if (packed != Mth.packDegrees(this.lastHeadYaw)) {
			DecoyPackets.send(viewer, new ClientboundRotateHeadPacket(this.dummy, packed));
		}
	}

	public void remove(ServerPlayer viewer) {
		if (viewer.hasDisconnected()) {
			return;
		}
		DecoyPackets.send(viewer, new ClientboundRemoveEntitiesPacket(this.entityId));
		DecoyPackets.send(viewer, new ClientboundPlayerInfoRemovePacket(List.of(this.uuid)));
	}

	/**
	 * Builds a ClientboundPlayerInfoUpdatePacket with arbitrary entry data.
	 *
	 * <p>The only public packet constructors accept ServerPlayer instances. Rather than
	 * creating throwaway ServerPlayers, we encode the exact wire format into a buffer and
	 * decode it with the packet's own stream codec, so all action writers stay in sync
	 * with the vanilla implementation.
	 */
	private static ClientboundPlayerInfoUpdatePacket createInfoPacket(
			ServerLevel level,
			EnumSet<ClientboundPlayerInfoUpdatePacket.Action> actions,
			List<ClientboundPlayerInfoUpdatePacket.Entry> entries) {
		RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
		try {
			buf.writeEnumSet(actions, ClientboundPlayerInfoUpdatePacket.Action.class);
			buf.writeVarInt(entries.size());
			for (ClientboundPlayerInfoUpdatePacket.Entry entry : entries) {
				buf.writeUUID(entry.profileId());
				for (ClientboundPlayerInfoUpdatePacket.Action action : actions) {
					switch (action) {
						case ADD_PLAYER -> {
							ByteBufCodecs.PLAYER_NAME.encode(buf, entry.profile().name());
							ByteBufCodecs.GAME_PROFILE_PROPERTIES.encode(buf, entry.profile().properties());
						}
						case UPDATE_GAME_MODE -> buf.writeVarInt(entry.gameMode().getId());
						case UPDATE_LISTED -> buf.writeBoolean(entry.listed());
						case UPDATE_LATENCY -> buf.writeVarInt(entry.latency());
						case UPDATE_DISPLAY_NAME -> FriendlyByteBuf.writeNullable(
								buf, entry.displayName(), ComponentSerialization.TRUSTED_STREAM_CODEC);
						case UPDATE_LIST_ORDER -> buf.writeVarInt(entry.listOrder());
						case UPDATE_HAT -> buf.writeBoolean(entry.showHat());
						case INITIALIZE_CHAT -> buf.writeBoolean(false);
					}
				}
			}
			ClientboundPlayerInfoUpdatePacket packet = ClientboundPlayerInfoUpdatePacket.STREAM_CODEC.decode(buf);
			return packet;
		} finally {
			buf.release();
		}
	}
}

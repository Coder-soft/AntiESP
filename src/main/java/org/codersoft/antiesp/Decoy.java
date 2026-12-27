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
 * SetEntityData. The client therefore constructs a RemotePlayer (instanceof Player),
 * which is exactly what player ESP mods filter for. The default invisibility shared
 * flag keeps it completely hidden from normal clients, while the vanilla glowing
 * outline path still renders it for ESP mods that force Entity#isCurrentlyGlowing.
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

	private Vec3 lastPos;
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
		this.profile = new GameProfile(this.uuid, this.name);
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
				ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE,
				ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED,
				ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY,
				ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME,
				ClientboundPlayerInfoUpdatePacket.Action.UPDATE_HAT,
				ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LIST_ORDER
		);
		viewer.connection.send(createInfoPacket(level, actions, List.of(entry)));

		Vec3 pos = computePos(viewer);
		float yaw = computeYaw(viewer, pos);
		float pitch = computePitch(viewer, pos, config);
		this.lastPos = pos;

		// 2. Spawn as EntityType.PLAYER -> client creates RemotePlayer from the profile.
		viewer.connection.send(new ClientboundAddEntityPacket(
				this.entityId, this.uuid, pos.x, pos.y, pos.z,
				pitch, yaw, Compat.playerType(), 0, Vec3.ZERO, yaw
		));

		// 3. Metadata: invisible (hidden to normal clients), full health, random skin
		// parts/crouch. Full health and model parts defeat naive metadata filters.
		viewer.connection.send(new ClientboundSetEntityDataPacket(this.entityId,
				buildMetadata(config, this.crouching, this.modelParts)));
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

	public void tick(ServerPlayer viewer, ServerLevel level, AntiEspConfig config, Random random) {
		this.tickCounter++;

		if (this.tickCounter % config.updateIntervalTicks != 0) {
			return;
		}

		Vec3 pos = computePos(viewer);
		Vec3 delta = pos.subtract(this.lastPos).scale(1.0 / config.updateIntervalTicks);
		float yaw = computeYaw(viewer, pos);
		float pitch = computePitch(viewer, pos, config);

		Compat.sendPositionSync(viewer, this.entityId, pos, delta, yaw, pitch);
		viewer.connection.send(new ClientboundRotateHeadPacket(this.dummy, Mth.packDegrees(yaw)));
		this.lastPos = pos;

		if (this.tickCounter >= this.nextCrouchTick) {
			this.crouching = !this.crouching;
			this.nextCrouchTick = this.tickCounter + DecoyUtil.randomRangeInt(random,
					config.crouchToggleMinTicks, config.crouchToggleMaxTicks);
			byte flags = buildFlags(config.invisible, this.crouching);
			viewer.connection.send(new ClientboundSetEntityDataPacket(this.entityId,
					List.of(SynchedEntityData.DataValue.create(EntityDataAccessors.antiesp$sharedFlags(), flags))));
		}

		if (this.tickCounter >= this.nextActionTick) {
			this.nextActionTick = this.tickCounter + DecoyUtil.randomRangeInt(random,
					config.actionIntervalMinTicks, config.actionIntervalMaxTicks);
			Compat.sendSwing(viewer, this.dummy, random.nextDouble() < config.offhandSwingChance);
		}
	}

	private Vec3 computePos(ServerPlayer viewer) {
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
		return Math.max(config.pitchMin, Math.min(config.pitchMax, pitch));
	}

	public void remove(ServerPlayer viewer) {
		if (viewer.hasDisconnected()) {
			return;
		}
		viewer.connection.send(new ClientboundRemoveEntitiesPacket(this.entityId));
		viewer.connection.send(new ClientboundPlayerInfoRemovePacket(List.of(this.uuid)));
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

package org.codersoft.antiesp;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PositionMoveRotation;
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
	public final int entityId;
	public final UUID uuid;
	public final String name;
	public final GameProfile profile;
	private final DummyEntity dummy;

	// Orbit parameters (relative to the viewer)
	private final double baseRadius;
	private final double radiusAmp;
	private final double radiusFreq;
	private final double baseAngle;
	private final double angularSpeed;
	private final double baseHeight;
	private final double bobAmp;
	private final double bobFreq;
	private final double bobPhase;
	private final double phase;

	private Vec3 lastPos;
	private int tickCounter;
	private int nextActionTick;
	private int nextCrouchTick;
	private boolean crouching;
	private final int lifetimeTicks;
	private final byte modelParts;
	private final float basePitch;

	public Decoy(ServerPlayer viewer, ServerLevel level, int entityId, Random random, AntiEspConfig config) {
		this.entityId = entityId;
		this.uuid = UUID.randomUUID();
		this.name = DecoyManager.nextName(random);
		this.profile = new GameProfile(this.uuid, this.name);
		this.dummy = new DummyEntity(level, entityId);

		double rMax = Math.max(config.minRadius, config.radius);
		this.baseRadius = config.minRadius + random.nextDouble() * Math.max(0.0, rMax - config.minRadius);
		this.radiusAmp = Math.min(2.5, Math.max(0.0, config.radius - this.baseRadius)) * random.nextDouble();
		this.radiusFreq = 0.15 + random.nextDouble() * 0.45;
		this.baseAngle = random.nextDouble() * Math.PI * 2.0;
		double speed = config.orbitSpeed * (0.45 + random.nextDouble() * 1.1);
		this.angularSpeed = (random.nextBoolean() ? 1.0 : -1.0) * speed;
		this.baseHeight = 1.0 + random.nextDouble() * config.heightSpread;
		this.bobAmp = 0.15 + random.nextDouble() * 0.65;
		this.bobFreq = 0.6 + random.nextDouble() * 1.6;
		this.bobPhase = random.nextDouble() * Math.PI * 2.0;
		this.phase = random.nextDouble() * Math.PI * 2.0;
		this.modelParts = (byte) (0x7f & (random.nextInt(128) | 0x40));
		this.basePitch = (float) (random.nextGaussian() * 8.0);
		this.crouching = random.nextInt(5) == 0;
		this.tickCounter = 0;
		this.nextActionTick = 20 + random.nextInt(100);
		this.nextCrouchTick = 40 + random.nextInt(200);
		this.lifetimeTicks = config.decoyLifetimeSeconds > 0
				? (int) ((config.decoyLifetimeSeconds * 0.5 + random.nextDouble() * config.decoyLifetimeSeconds) * 20.0)
				: Integer.MAX_VALUE;

		// 1. Player info entry MUST arrive before AddEntity; otherwise the client drops
		// the spawn ("Server attempted to add player prior to sending player info").
		ClientboundPlayerInfoUpdatePacket.Entry entry = new ClientboundPlayerInfoUpdatePacket.Entry(
				this.uuid,
				this.profile,
				config.listed,
				15 + random.nextInt(220),
				random.nextInt(8) == 0 ? net.minecraft.world.level.GameType.ADVENTURE : net.minecraft.world.level.GameType.SURVIVAL,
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
		float pitch = computePitch(viewer, pos);
		this.lastPos = pos;

		// 2. Spawn as EntityType.PLAYER -> client creates RemotePlayer from the profile.
		viewer.connection.send(new ClientboundAddEntityPacket(
				this.entityId, this.uuid, pos.x, pos.y, pos.z,
				pitch, yaw, EntityType.PLAYER, 0, Vec3.ZERO, yaw
		));

		// 3. Metadata: invisible (hidden to normal clients), full health, random skin
		// parts/crouch. Full health and model parts defeat naive metadata filters.
		viewer.connection.send(new ClientboundSetEntityDataPacket(this.entityId, buildMetadata(config, this.crouching, this.modelParts)));
	}

	private static List<SynchedEntityData.DataValue<?>> buildMetadata(AntiEspConfig config, boolean crouching, byte modelParts) {
		List<SynchedEntityData.DataValue<?>> data = new ArrayList<>(3);
		byte flags = buildFlags(config.invisible, crouching);
		data.add(SynchedEntityData.DataValue.create(EntityDataAccessors.antiesp$sharedFlags(), flags));
		data.add(SynchedEntityData.DataValue.create(LivingEntityDataAccessors.antiesp$health(), 20.0F));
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
		float pitch = computePitch(viewer, pos);

		viewer.connection.send(new ClientboundEntityPositionSyncPacket(
				this.entityId,
				new PositionMoveRotation(pos, delta, yaw, pitch),
				false
		));
		viewer.connection.send(new ClientboundRotateHeadPacket(this.dummy, Mth.packDegrees(yaw)));
		this.lastPos = pos;

		if (this.tickCounter >= this.nextCrouchTick) {
			this.crouching = !this.crouching;
			this.nextCrouchTick = this.tickCounter + 60 + random.nextInt(240);
			byte flags = buildFlags(config.invisible, this.crouching);
			viewer.connection.send(new ClientboundSetEntityDataPacket(this.entityId,
					List.of(SynchedEntityData.DataValue.create(EntityDataAccessors.antiesp$sharedFlags(), flags))));
		}

		if (this.tickCounter >= this.nextActionTick) {
			this.nextActionTick = this.tickCounter + 40 + random.nextInt(200);
			viewer.connection.send(new ClientboundAnimatePacket(this.dummy,
					random.nextInt(4) == 0 ? ClientboundAnimatePacket.SWING_OFF_HAND : ClientboundAnimatePacket.SWING_MAIN_HAND));
		}
	}

	private Vec3 computePos(ServerPlayer viewer) {
		double t = this.tickCounter / 20.0;
		double angle = this.baseAngle + this.angularSpeed * t;
		double radius = this.baseRadius + this.radiusAmp * Math.sin(t * this.radiusFreq + this.phase);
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

	private float computePitch(ServerPlayer viewer, Vec3 pos) {
		double dx = viewer.getX() - pos.x;
		double dz = viewer.getZ() - pos.z;
		double dy = viewer.getEyeY() - (pos.y + 1.62);
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		float lookPitch = (float) Math.toDegrees(Math.atan2(-dy, Math.max(0.001, horizontal)));
		return Mth.clamp(lookPitch + this.basePitch, -60.0F, 60.0F);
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

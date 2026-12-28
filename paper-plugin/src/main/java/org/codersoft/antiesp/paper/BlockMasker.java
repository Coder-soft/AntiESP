package org.codersoft.antiesp.paper;

import com.mojang.datafixers.util.Pair;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityLinkPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Predicate;

/**
 * Masks real ores, storage blocks/block entities and real entities out of
 * clientbound packets while letting marked decoy packets pass through unchanged.
 *
 * When visibility-aware masking is enabled, chunks are initially masked and a
 * server-thread pass reveals occluded targets once they actually enter the
 * player's line of sight (and hides them again when they become occluded).
 */
public final class BlockMasker {
	private static final ThreadLocal<Boolean> BYPASS = ThreadLocal.withInitial(() -> Boolean.FALSE);
	private static final Field PCD_BUFFER_FIELD = findField(ClientboundLevelChunkPacketData.class, "buffer", true);
	private static final Field PCD_BLOCK_ENTITIES_FIELD = findField(ClientboundLevelChunkPacketData.class, "blockEntitiesData", true);
	private static final Field PCD_EXTRA_PACKETS_FIELD = findField(ClientboundLevelChunkPacketData.class, "extraPackets", false);
	private static final Class<?> BE_INFO_CLASS = findClass("net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData$BlockEntityInfo");
	private static final Field BE_INFO_TYPE_FIELD = BE_INFO_CLASS == null ? null : findField(BE_INFO_CLASS, "type", true);
	private static final Field SECTION_POS_FIELD = findField(ClientboundSectionBlocksUpdatePacket.class, "sectionPos", true);
	private static final Field POSITIONS_FIELD = findField(ClientboundSectionBlocksUpdatePacket.class, "positions", true);
	private static final Field STATES_FIELD = findField(ClientboundSectionBlocksUpdatePacket.class, "states", true);
	private static final Field MOVE_ENTITY_ID = findField(ClientboundMoveEntityPacket.class, "entityId", false);
	private static final Field ROTATE_HEAD_ENTITY_ID = findField(ClientboundRotateHeadPacket.class, "entityId", false);
	private static volatile Plan plan = Plan.empty(new AntiEspConfig());
	private static volatile long lastErrorLog;

	private static final Map<ResourceKey<Level>, LevelIndex> LEVELS = new ConcurrentHashMap<>();
	private static final Map<UUID, ViewerState> VIEWERS = new ConcurrentHashMap<>();
	private static long tickCounter;

	private BlockMasker() {
	}

	static void reload(AntiEspConfig config) {
		try {
			plan = Plan.build(config == null ? new AntiEspConfig() : config);
		} catch (Throwable t) {
			AntiEspPlugin.LOGGER.log(java.util.logging.Level.WARNING,
					"AntiESP: could not build block mask plan yet", t);
			plan = Plan.empty(config == null ? new AntiEspConfig() : config);
		}
		resetVisibilityState();
	}

	static void resetVisibilityState() {
		LEVELS.clear();
		for (ViewerState viewer : VIEWERS.values()) {
			viewer.resetBlocks();
		}
	}

	public static void onChunkUnload(ResourceKey<Level> dimension, int chunkX, int chunkZ) {
		LevelIndex index = LEVELS.get(dimension);
		if (index == null) {
			return;
		}
		index.chunks.remove(chunkKey(chunkX, chunkZ));
	}

	static boolean isHiddenBlock(BlockState state) {
		Plan current = plan;
		if (current == null || current.config == null || !current.config.enabled || state == null) {
			return false;
		}
		return isHiddenState(current, state);
	}

	public static boolean isBypassing() {
		return Boolean.TRUE.equals(BYPASS.get());
	}

	public static boolean setBypassing(boolean value) {
		boolean previous = isBypassing();
		if (value) {
			BYPASS.set(Boolean.TRUE);
		} else {
			BYPASS.remove();
		}
		return previous;
	}

	public static void onDisconnect(ServerPlayer player) {
		if (player != null) {
			VIEWERS.remove(player.getUUID());
		}
	}

	public static void onServerStopping() {
		LEVELS.clear();
		VIEWERS.clear();
	}

	public static Packet<?> process(ServerPlayer player, LevelContext context, Packet<?> packet) {
		if (packet == null) {
			return null;
		}
		if (DecoyPackets.consume(packet)) {
			return packet;
		}
		Plan current = plan;
		if (current == null || current.config == null) {
			return packet;
		}
		AntiEspConfig config = current.config;
		if (!config.enabled || (!config.hideRealOres && !config.hideRealStorage && !config.visibilityEntityCulling)) {
			return packet;
		}
		try {
			if (packet instanceof ClientboundBundlePacket bundle) {
				return processBundle(player, context, bundle, current);
			}
			if (packet instanceof ClientboundBlockEntityDataPacket blockEntity) {
				if (config.hideRealStorage && current.hiddenStorageBeTypes.contains(blockEntity.getType())) {
					if (!config.visibilityAwareMasking) {
						return null;
					}
					if (player != null) {
						ViewerState viewer = VIEWERS.get(player.getUUID());
						if (viewer != null && viewer.isRevealed(blockEntity.getPos())) {
							return packet;
						}
					}
					return null;
				}
				return packet;
			}
			if (context != null) {
				if (packet instanceof ClientboundLevelChunkWithLightPacket chunk) {
					return maskChunkPacket(player, context, chunk, current);
				}
				if (packet instanceof ClientboundBlockUpdatePacket update) {
					return processBlockUpdate(player, context, update, current);
				}
				if (packet instanceof ClientboundSectionBlocksUpdatePacket section) {
					processSectionPacket(player, context, section, current);
					return packet;
				}
			}
			if (config.visibilityEntityCulling && player != null) {
				Packet<?> result = processEntityPacket(player, packet, current);
				if (result != packet) {
					return result;
				}
			}
		} catch (Throwable t) {
			logMaskError(t);
		}
		return packet;
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static Packet<?> processBundle(ServerPlayer player, LevelContext context,
			ClientboundBundlePacket bundle, Plan current) {
		List<Packet<? super ClientGamePacketListener>> kept = new ArrayList<>();
		boolean changed = false;
		for (Packet<? super ClientGamePacketListener> sub : bundle.subPackets()) {
			Packet<?> processed = process(player, context, sub);
			if (processed == null) {
				changed = true;
				continue;
			}
			if (processed != sub) {
				changed = true;
			}
			kept.add((Packet<? super ClientGamePacketListener>) processed);
		}
		if (!changed) {
			return bundle;
		}
		if (kept.isEmpty()) {
			return null;
		}
		return new ClientboundBundlePacket((Iterable) kept);
	}

	private static Packet<?> maskChunkPacket(ServerPlayer player, LevelContext context,
			ClientboundLevelChunkWithLightPacket packet, Plan current) {
		AntiEspConfig config = current.config;
		boolean maskOres = config.hideRealOres && !current.oreFillers.isEmpty();
		boolean maskStorage = config.hideRealStorage && config.storageMaskBlockStates && !current.hiddenStorageBlocks.isEmpty();
		boolean collectStorage = config.hideRealStorage
				&& (!current.hiddenStorageBlocks.isEmpty() || !current.hiddenStorageBeTypes.isEmpty());
		boolean filterBe = config.hideRealStorage && !current.hiddenStorageBeTypes.isEmpty();
		if (!maskOres && !maskStorage && !collectStorage) {
			return packet;
		}
		ClientboundLevelChunkPacketData data = packet.getChunkData();
		if (data == null) {
			return packet;
		}
		boolean visibility = config.visibilityAwareMasking;
		int chunkX = 0;
		int chunkZ = 0;
		if (visibility) {
			chunkX = packet.getX();
			chunkZ = packet.getZ();
		}
		List<Long> hiddenPositions = visibility ? new ArrayList<>() : null;
		if (maskOres || maskStorage || collectStorage) {
			rewriteChunkBuffer(context, data, current, maskOres, maskStorage, collectStorage,
					visibility, chunkX, chunkZ, hiddenPositions);
		}
		if (filterBe) {
			filterBlockEntities(data, current);
		}
		if (visibility && hiddenPositions != null && !hiddenPositions.isEmpty()) {
			enqueueChunkRegistration(context.dimension, chunkX, chunkZ, hiddenPositions);
		}
		if (visibility && player != null) {
			ViewerState viewer = viewer(player.getUUID());
			viewer.clearRevealedInChunk(chunkX, chunkZ);
			viewer.markDirty();
		}
		return packet;
	}

	private static void rewriteChunkBuffer(LevelContext context, ClientboundLevelChunkPacketData data, Plan current,
			boolean maskOres, boolean maskStorage, boolean collectStorage,
			boolean visibility, int chunkX, int chunkZ, List<Long> hiddenPositions) {
		if (PCD_BUFFER_FIELD == null) {
			return;
		}
		byte[] oldBuffer;
		try {
			oldBuffer = (byte[]) PCD_BUFFER_FIELD.get(data);
		} catch (Throwable t) {
			logMaskError(t);
			return;
		}
		if (oldBuffer == null || oldBuffer.length == 0) {
			return;
		}
		FriendlyByteBuf in = null;
		FriendlyByteBuf out = null;
		try {
			in = new FriendlyByteBuf(Unpooled.wrappedBuffer(oldBuffer));
			out = new FriendlyByteBuf(Unpooled.buffer(oldBuffer.length));
			boolean changed = false;
			Predicate<BlockState> hiddenPredicate = state -> {
				Block block = state.getBlock();
				if (maskOres && current.oreFillers.containsKey(block)) {
					return true;
				}
				if (collectStorage && current.hiddenStorageBlocks.contains(block)) {
					return true;
				}
				return false;
			};
			for (int sectionIndex = 0; sectionIndex < context.sectionsCount; sectionIndex++) {
				int start = in.readerIndex();
				LevelChunkSection section = new LevelChunkSection(context.factory);
				section.read(in);
				int end = in.readerIndex();
				if (!section.maybeHas(hiddenPredicate)) {
					out.writeBytes(in, start, end - start);
					continue;
				}
				boolean sectionChanged = false;
				int baseY = context.minY + sectionIndex * 16;
				for (int y = 0; y < 16; y++) {
					for (int z = 0; z < 16; z++) {
						for (int x = 0; x < 16; x++) {
							BlockState state = section.getBlockState(x, y, z);
							Block block = state.getBlock();
							boolean hiddenOre = maskOres && current.oreFillers.containsKey(block);
							boolean hiddenStorage = collectStorage && current.hiddenStorageBlocks.contains(block);
							if (!hiddenOre && !hiddenStorage) {
								continue;
							}
							if (visibility && hiddenPositions != null) {
								hiddenPositions.add(BlockPos.asLong(
										(chunkX << 4) + x, baseY + y, (chunkZ << 4) + z));
							}
							BlockState replacement = null;
							if (hiddenOre) {
								replacement = current.oreFillers.get(block);
							} else if (maskStorage) {
								replacement = current.storageFillerOverride != null
										? current.storageFillerOverride
										: autoStorageFiller(context, baseY + y);
							}
							if (replacement != null) {
								section.setBlockState(x, y, z, replacement);
								sectionChanged = true;
							}
						}
					}
				}
				if (sectionChanged) {
					section.recalcBlockCounts();
					changed = true;
				}
				section.write(out);
			}
			if (in.readableBytes() > 0) {
				out.writeBytes(in, in.readerIndex(), in.readableBytes());
			}
			if (changed) {
				byte[] newBuffer = new byte[out.readableBytes()];
				out.getBytes(out.readerIndex(), newBuffer);
				PCD_BUFFER_FIELD.set(data, newBuffer);
			}
		} catch (Throwable t) {
			logMaskError(t);
		} finally {
			if (in != null) {
				in.release();
			}
			if (out != null) {
				out.release();
			}
		}
	}

	private static void filterBlockEntities(ClientboundLevelChunkPacketData data, Plan current) {
		if (PCD_BLOCK_ENTITIES_FIELD != null && BE_INFO_TYPE_FIELD != null) {
			try {
				Object raw = PCD_BLOCK_ENTITIES_FIELD.get(data);
				if (raw instanceof List<?> list && !list.isEmpty()) {
					List<Object> kept = new ArrayList<>(list.size());
					boolean removed = false;
					for (Object info : list) {
						if (info == null) {
							continue;
						}
						Object type = BE_INFO_TYPE_FIELD.get(info);
						if (type instanceof BlockEntityType<?> blockEntityType && current.hiddenStorageBeTypes.contains(blockEntityType)) {
							removed = true;
							continue;
						}
						kept.add(info);
					}
					if (removed) {
						PCD_BLOCK_ENTITIES_FIELD.set(data, kept);
					}
				}
			} catch (Throwable t) {
				logMaskError(t);
			}
		}
		filterExtraPackets(data, current);
	}

	private static void filterExtraPackets(ClientboundLevelChunkPacketData data, Plan current) {
		if (PCD_EXTRA_PACKETS_FIELD == null) {
			return;
		}
		try {
			Object raw = PCD_EXTRA_PACKETS_FIELD.get(data);
			if (!(raw instanceof List<?> list) || list.isEmpty()) {
				return;
			}
			List<Packet<?>> kept = new ArrayList<>(list.size());
			boolean removed = false;
			for (Object entry : list) {
				if (entry instanceof ClientboundBlockEntityDataPacket be
						&& current.hiddenStorageBeTypes.contains(be.getType())) {
					removed = true;
					continue;
				}
				if (entry instanceof Packet<?> other) {
					kept.add(other);
				}
			}
			if (removed) {
				PCD_EXTRA_PACKETS_FIELD.set(data, kept);
			}
		} catch (Throwable t) {
			logMaskError(t);
		}
	}

	private static Packet<?> processBlockUpdate(ServerPlayer player, LevelContext context,
			ClientboundBlockUpdatePacket update, Plan current) {
		AntiEspConfig config = current.config;
		BlockPos pos = update.getPos();
		BlockState state = update.getBlockState();
		boolean maskOres = config.hideRealOres && !current.oreFillers.isEmpty();
		boolean maskStorage = config.hideRealStorage && config.storageMaskBlockStates && !current.hiddenStorageBlocks.isEmpty();
		BlockState replacement = maskState(current, context, pos.getY(), state, maskOres, maskStorage);
		boolean visibility = config.visibilityAwareMasking;
		if (visibility) {
			LevelIndex index = levelIndex(context.dimension);
			index.changeEvents.add(pos.asLong());
			if (player != null) {
				ViewerState viewer = viewer(player.getUUID());
				viewer.removeRevealed(pos);
				viewer.markDirty();
			}
		}
		if (replacement != null && replacement != state) {
			return new ClientboundBlockUpdatePacket(pos, replacement);
		}
		return update;
	}

	private static void processSectionPacket(ServerPlayer player, LevelContext context,
			ClientboundSectionBlocksUpdatePacket packet, Plan current) {
		if (SECTION_POS_FIELD == null || POSITIONS_FIELD == null || STATES_FIELD == null) {
			return;
		}
		AntiEspConfig config = current.config;
		boolean maskOres = config.hideRealOres && !current.oreFillers.isEmpty();
		boolean maskStorage = config.hideRealStorage && config.storageMaskBlockStates && !current.hiddenStorageBlocks.isEmpty();
		if (!maskOres && !maskStorage && !config.visibilityAwareMasking) {
			return;
		}
		try {
			synchronized (packet) {
				SectionPos sectionPos = (SectionPos) SECTION_POS_FIELD.get(packet);
				short[] positions = (short[]) POSITIONS_FIELD.get(packet);
				BlockState[] states = (BlockState[]) STATES_FIELD.get(packet);
				if (sectionPos == null || positions == null || states == null) {
					return;
				}
				boolean visibility = config.visibilityAwareMasking;
				LevelIndex index = visibility ? levelIndex(context.dimension) : null;
				ViewerState viewer = visibility && player != null ? viewer(player.getUUID()) : null;
				for (int i = 0; i < states.length; i++) {
					BlockState state = states[i];
					if (state == null) {
						continue;
					}
					int x = sectionPos.relativeToBlockX(positions[i]);
					int y = sectionPos.relativeToBlockY(positions[i]);
					int z = sectionPos.relativeToBlockZ(positions[i]);
					if (visibility) {
						BlockPos pos = new BlockPos(x, y, z);
						index.changeEvents.add(pos.asLong());
						if (viewer != null) {
							viewer.removeRevealed(pos);
							viewer.markDirty();
						}
					}
					BlockState replacement = maskState(current, context, y, state, maskOres, maskStorage);
					if (replacement != null) {
						states[i] = replacement;
					}
				}
			}
		} catch (Throwable t) {
			logMaskError(t);
		}
	}

	private static BlockState maskState(Plan current, LevelContext context, int y, BlockState state) {
		AntiEspConfig config = current.config;
		boolean maskOres = config.hideRealOres && !current.oreFillers.isEmpty();
		boolean maskStorage = config.hideRealStorage && config.storageMaskBlockStates && !current.hiddenStorageBlocks.isEmpty();
		return maskState(current, context, y, state, maskOres, maskStorage);
	}

	private static BlockState maskState(Plan current, LevelContext context, int y, BlockState state,
			boolean maskOres, boolean maskStorage) {
		if (state == null) {
			return null;
		}
		Block block = state.getBlock();
		if (maskOres) {
			BlockState filler = current.oreFillers.get(block);
			if (filler != null) {
				return filler;
			}
		}
		if (maskStorage && current.hiddenStorageBlocks.contains(block)) {
			return current.storageFillerOverride != null ? current.storageFillerOverride : autoStorageFiller(context, y);
		}
		return null;
	}

	private static BlockState autoStorageFiller(LevelContext context, int y) {
		if (Level.NETHER.equals(context.dimension)) {
			return Blocks.NETHERRACK.defaultBlockState();
		}
		if (Level.END.equals(context.dimension)) {
			return Blocks.END_STONE.defaultBlockState();
		}
		return (y < 0 ? Blocks.DEEPSLATE : Blocks.STONE).defaultBlockState();
	}

	private static BlockState autoOreFiller(Block block) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(block);
		if (id != null) {
			String path = id.getPath();
			if (path.startsWith("deepslate_")) {
				return Blocks.DEEPSLATE.defaultBlockState();
			}
			if (path.equals("nether_gold_ore") || path.equals("nether_quartz_ore") || path.equals("ancient_debris")) {
				return Blocks.NETHERRACK.defaultBlockState();
			}
		}
		return Blocks.STONE.defaultBlockState();
	}

	private static BlockState resolveFiller(String raw) {
		Block block = DecoyUtil.block(raw);
		if (block == null) {
			return null;
		}
		BlockState state = block.defaultBlockState();
		return state.isAir() ? null : state;
	}

	private static void logMaskError(Throwable t) {
		long now = System.currentTimeMillis();
		if (now - lastErrorLog > 10_000L) {
			lastErrorLog = now;
			AntiEspPlugin.LOGGER.log(java.util.logging.Level.WARNING, "AntiESP: failed to mask packet", t);
		}
	}

	// ---------------------------------------------------------------------
	// Entity visibility culling
	// ---------------------------------------------------------------------

	private static Packet<?> processEntityPacket(ServerPlayer player, Packet<?> packet, Plan current) {
		AntiEspConfig config = current.config;
		if (!config.visibilityEntityCulling) {
			return packet;
		}
		if (packet instanceof ClientboundAddEntityPacket add) {
			ViewerState viewer = viewer(player.getUUID());
			int id = add.getId();
			viewer.visibleEntities.remove(id);
			viewer.hiddenEntities.add(id);
			return null;
		}
		if (packet instanceof ClientboundRemoveEntitiesPacket remove) {
			ViewerState viewer = VIEWERS.get(player.getUUID());
			if (viewer != null) {
				for (int id : remove.getEntityIds().toIntArray()) {
					viewer.hiddenEntities.remove(id);
					viewer.visibleEntities.remove(id);
				}
			}
			return packet;
		}
		ViewerState viewer = VIEWERS.get(player.getUUID());
		if (viewer == null || viewer.hiddenEntities.isEmpty()) {
			return packet;
		}
		if (packet instanceof ClientboundSetPassengersPacket passengers) {
			if (viewer.hiddenEntities.contains(passengers.getVehicle())) {
				return null;
			}
			for (int id : passengers.getPassengers()) {
				if (viewer.hiddenEntities.contains(id)) {
					return null;
				}
			}
			return packet;
		}
		if (packet instanceof ClientboundSetEntityLinkPacket link) {
			if (viewer.hiddenEntities.contains(link.getSourceId())
					|| viewer.hiddenEntities.contains(link.getDestId())) {
				return null;
			}
			return packet;
		}
		int id = entityIdOfPacket(packet);
		if (id != -1 && viewer.hiddenEntities.contains(id)) {
			return null;
		}
		return packet;
	}

	private static int entityIdOfPacket(Packet<?> packet) {
		if (packet instanceof ClientboundSetEntityDataPacket p) {
			return p.id();
		}
		if (packet instanceof ClientboundSetEquipmentPacket p) {
			return p.getEntity();
		}
		if (packet instanceof ClientboundUpdateAttributesPacket p) {
			return p.getEntityId();
		}
		if (packet instanceof ClientboundEntityPositionSyncPacket p) {
			return p.id();
		}
		if (packet instanceof ClientboundTeleportEntityPacket p) {
			return p.id();
		}
		if (packet instanceof ClientboundAnimatePacket p) {
			return p.getId();
		}
		if (packet instanceof ClientboundMoveEntityPacket && MOVE_ENTITY_ID != null) {
			try {
				return MOVE_ENTITY_ID.getInt(packet);
			} catch (Throwable ignored) {
			}
		}
		if (packet instanceof ClientboundRotateHeadPacket && ROTATE_HEAD_ENTITY_ID != null) {
			try {
				return ROTATE_HEAD_ENTITY_ID.getInt(packet);
			} catch (Throwable ignored) {
			}
		}
		return -1;
	}

	private static void revealEntity(ServerPlayer viewer, Entity entity) {
		int id = entity.getId();
		ClientboundAddEntityPacket add = new ClientboundAddEntityPacket(
				id,
				entity.getUUID(),
				entity.getX(),
				entity.getY(),
				entity.getZ(),
				entity.getXRot(),
				entity.getYRot(),
				entity.getType(),
				0,
				entity.getDeltaMovement(),
				entity.getYHeadRot()
		);
		sendBypassed(viewer, add);
		List<SynchedEntityData.DataValue<?>> data = entity.getEntityData().getNonDefaultValues();
		if (data != null && !data.isEmpty()) {
			sendBypassed(viewer, new ClientboundSetEntityDataPacket(id, data));
		}
		if (entity instanceof LivingEntity living) {
			List<Pair<EquipmentSlot, ItemStack>> slots = new ArrayList<>();
			for (EquipmentSlot slot : EquipmentSlot.values()) {
				ItemStack stack = living.getItemBySlot(slot);
				if (stack != null && !stack.isEmpty()) {
					slots.add(Pair.of(slot, stack));
				}
			}
			if (!slots.isEmpty()) {
				sendBypassed(viewer, new ClientboundSetEquipmentPacket(id, slots));
			}
			Collection<AttributeInstance> attributes = living.getAttributes().getSyncableAttributes();
			if (attributes != null && !attributes.isEmpty()) {
				sendBypassed(viewer, new ClientboundUpdateAttributesPacket(id, attributes));
			}
		}
	}

	private static void hideEntity(ServerPlayer viewer, int entityId) {
		sendBypassed(viewer, new ClientboundRemoveEntitiesPacket(entityId));
	}

	private static void sendBypassed(ServerPlayer viewer, Packet<?> packet) {
		if (viewer == null || viewer.hasDisconnected()) {
			return;
		}
		DecoyPackets.mark(packet);
		viewer.connection.send(packet);
	}

	private static void tickEntities(ServerPlayer player, ServerLevel level, ViewerState viewer,
			AntiEspConfig config) {
		if (!config.visibilityEntityCulling) {
			restoreHiddenEntities(player, level, viewer);
			return;
		}
		int budget = Math.max(1, config.visibilityEntityChecksPerTick);
		if (!viewer.hiddenEntities.isEmpty()) {
			if (viewer.hiddenEntityIter == null || !viewer.hiddenEntityIter.hasNext()) {
				viewer.hiddenEntityIter = viewer.hiddenEntities.iterator();
			}
			for (int i = 0; i < budget; i++) {
				if (!viewer.hiddenEntityIter.hasNext()) {
					viewer.hiddenEntityIter = viewer.hiddenEntities.iterator();
					if (!viewer.hiddenEntityIter.hasNext()) {
						break;
					}
				}
				int id = viewer.hiddenEntityIter.next();
				Entity entity = level.getEntity(id);
				if (entity == null || entity.isRemoved()) {
					viewer.hiddenEntities.remove(id);
					continue;
				}
				if (isEntityVisible(level, player, entity, config.visibilityEntityMaxDistance)) {
					viewer.hiddenEntities.remove(id);
					viewer.visibleEntities.add(id);
					revealEntity(player, entity);
				}
			}
		}
		if (!viewer.visibleEntities.isEmpty()) {
			if (viewer.visibleEntityIter == null || !viewer.visibleEntityIter.hasNext()) {
				viewer.visibleEntityIter = viewer.visibleEntities.iterator();
			}
			for (int i = 0; i < budget; i++) {
				if (!viewer.visibleEntityIter.hasNext()) {
					viewer.visibleEntityIter = viewer.visibleEntities.iterator();
					if (!viewer.visibleEntityIter.hasNext()) {
						break;
					}
				}
				int id = viewer.visibleEntityIter.next();
				Entity entity = level.getEntity(id);
				if (entity == null || entity.isRemoved()) {
					viewer.visibleEntities.remove(id);
					continue;
				}
				if (!isEntityVisible(level, player, entity, config.visibilityEntityMaxDistance)) {
					viewer.visibleEntities.remove(id);
					viewer.hiddenEntities.add(id);
					hideEntity(player, id);
				}
			}
		}
	}

	private static void restoreHiddenEntities(ServerPlayer player, ServerLevel level, ViewerState viewer) {
		if (viewer.hiddenEntities.isEmpty()) {
			viewer.visibleEntities.clear();
			return;
		}
		for (int id : new ArrayList<>(viewer.hiddenEntities)) {
			Entity entity = level.getEntity(id);
			if (entity != null && !entity.isRemoved()) {
				revealEntity(player, entity);
			}
		}
		viewer.hiddenEntities.clear();
		viewer.visibleEntities.clear();
		viewer.hiddenEntityIter = null;
		viewer.visibleEntityIter = null;
	}

	private static boolean isEntityVisible(ServerLevel level, ServerPlayer viewer, Entity entity, double maxDistance) {
		if (entity == viewer || entity.isRemoved()) {
			return false;
		}
		Vec3 eye = viewer.getEyePosition();
		AABB box = entity.getBoundingBox();
		Vec3 center = box.getCenter();
		if (center.distanceToSqr(eye) > (maxDistance + 1.0) * (maxDistance + 1.0)) {
			return false;
		}
		if (rayClearToPoint(level, eye, center)) {
			return true;
		}
		Vec3 eyePoint = entity.getEyePosition();
		if (eyePoint.distanceToSqr(center) > 0.01 && rayClearToPoint(level, eye, eyePoint)) {
			return true;
		}
		double minX = box.minX + 0.05;
		double maxX = box.maxX - 0.05;
		double minY = box.minY + 0.05;
		double maxY = box.maxY - 0.05;
		double minZ = box.minZ + 0.05;
		double maxZ = box.maxZ - 0.05;
		if (maxX < minX) {
			minX = maxX = center.x;
		}
		if (maxY < minY) {
			minY = maxY = center.y;
		}
		if (maxZ < minZ) {
			minZ = maxZ = center.z;
		}
		for (int xi = 0; xi < 2; xi++) {
			double x = xi == 0 ? minX : maxX;
			for (int yi = 0; yi < 2; yi++) {
				double y = yi == 0 ? minY : maxY;
				for (int zi = 0; zi < 2; zi++) {
					double z = zi == 0 ? minZ : maxZ;
					if (rayClearToPoint(level, eye, new Vec3(x, y, z))) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private static boolean rayClearToPoint(Level level, Vec3 from, Vec3 to) {
		double dx = to.x - from.x;
		double dy = to.y - from.y;
		double dz = to.z - from.z;
		int x = (int) Math.floor(from.x);
		int y = (int) Math.floor(from.y);
		int z = (int) Math.floor(from.z);
		int endX = (int) Math.floor(to.x);
		int endY = (int) Math.floor(to.y);
		int endZ = (int) Math.floor(to.z);
		int stepX = dx > 0 ? 1 : (dx < 0 ? -1 : 0);
		int stepY = dy > 0 ? 1 : (dy < 0 ? -1 : 0);
		int stepZ = dz > 0 ? 1 : (dz < 0 ? -1 : 0);
		double tDeltaX = stepX == 0 ? Double.MAX_VALUE : Math.abs(1.0 / dx);
		double tDeltaY = stepY == 0 ? Double.MAX_VALUE : Math.abs(1.0 / dy);
		double tDeltaZ = stepZ == 0 ? Double.MAX_VALUE : Math.abs(1.0 / dz);
		double tMaxX = stepX == 0 ? Double.MAX_VALUE
				: (stepX > 0 ? (x + 1 - from.x) : (from.x - x)) * tDeltaX;
		double tMaxY = stepY == 0 ? Double.MAX_VALUE
				: (stepY > 0 ? (y + 1 - from.y) : (from.y - y)) * tDeltaY;
		double tMaxZ = stepZ == 0 ? Double.MAX_VALUE
				: (stepZ > 0 ? (z + 1 - from.z) : (from.z - z)) * tDeltaZ;
		for (int i = 0; i < 1024; i++) {
			if (x == endX && y == endY && z == endZ) {
				return true;
			}
			if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
				x += stepX;
				tMaxX += tDeltaX;
			} else if (tMaxY <= tMaxZ) {
				y += stepY;
				tMaxY += tDeltaY;
			} else {
				z += stepZ;
				tMaxZ += tDeltaZ;
			}
			if (x == endX && y == endY && z == endZ) {
				BlockState endState = level.getBlockState(new BlockPos(x, y, z));
				return !occludes(endState);
			}
			BlockState state = level.getBlockState(new BlockPos(x, y, z));
			if (occludes(state)) {
				return false;
			}
		}
		return true;
	}

	// ---------------------------------------------------------------------
	// Server-thread visibility tracking
	// ---------------------------------------------------------------------

	public static void tick() {
		MinecraftServer server = MinecraftServer.getServer();
		if (server == null) {
			return;
		}
		tickCounter++;
		Plan current = plan;
		if (current == null || current.config == null) {
			return;
		}
		AntiEspConfig config = current.config;
		boolean blockVisibility = config.enabled && config.visibilityAwareMasking
				&& (config.hideRealOres || config.hideRealStorage);
		boolean entityVisibility = config.enabled && config.visibilityEntityCulling;
		if (!blockVisibility && !entityVisibility) {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				ViewerState viewer = VIEWERS.get(player.getUUID());
				if (viewer != null && !viewer.hiddenEntities.isEmpty()
						&& player.level() instanceof ServerLevel level) {
					restoreHiddenEntities(player, level, viewer);
				}
			}
			return;
		}
		if (blockVisibility) {
			for (ServerLevel level : server.getAllLevels()) {
				processLevelEvents(level, current, config);
			}
		}
		int interval = Math.max(1, config.visibilityUpdateIntervalTicks);
		boolean scanTick = tickCounter % interval == 0;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			ViewerState viewer = viewer(player.getUUID());
			viewer.player = player;
			if (!(player.level() instanceof ServerLevel level)) {
				continue;
			}
			if (viewer.dimension != level.dimension()) {
				viewer.resetForDimension(level.dimension());
			}
			if (entityVisibility) {
				if (scanTick) {
					tickEntities(player, level, viewer, config);
				}
			} else if (!viewer.hiddenEntities.isEmpty()) {
				restoreHiddenEntities(player, level, viewer);
			}
			if (blockVisibility && scanTick) {
				tickBlocks(player, level, viewer, current, config);
			}
		}
	}

	private static void tickBlocks(ServerPlayer player, ServerLevel level, ViewerState viewer,
			Plan current, AntiEspConfig config) {
		Vec3 pos = player.position();
		boolean moved = viewer.lastSweepPos == null || viewer.lastSweepPos.distanceToSqr(pos) > 0.25;
		if (!viewer.sweeping) {
			if (viewer.dirty || moved || tickCounter - viewer.lastSweepTick >= 40) {
				startBlockSweep(player, level, viewer, config);
			}
		}
		if (!viewer.sweeping) {
			return;
		}
		int budget = Math.max(1, config.visibilityChecksPerTick);
		int processed = 0;
		while (viewer.sweepIndex < viewer.sweepList.size() && processed < budget) {
			long packed = viewer.sweepList.get(viewer.sweepIndex++);
			processed++;
			processSweepPos(player, level, viewer, current, config, packed);
		}
		if (viewer.sweepIndex >= viewer.sweepList.size()) {
			viewer.sweeping = false;
			viewer.sweepList = null;
			viewer.sweepIndex = 0;
			viewer.lastSweepTick = tickCounter;
		}
	}

	private static void startBlockSweep(ServerPlayer player, ServerLevel level, ViewerState viewer, AntiEspConfig config) {
		ArrayList<Long> list = new ArrayList<>();
		LongOpenHashSet seen = new LongOpenHashSet();
		for (long packed : viewer.snapshotRevealed()) {
			if (seen.add(packed)) {
				list.add(packed);
			}
		}
		LevelIndex index = LEVELS.get(level.dimension());
		if (index != null) {
			Vec3 eye = player.getEyePosition();
			int centerX = player.getBlockX() >> 4;
			int centerZ = player.getBlockZ() >> 4;
			int radiusChunks = (int) Math.ceil(config.visibilityMaxDistance / 16.0) + 1;
			double maxDist = config.visibilityMaxDistance + 1.0;
			double maxDistSq = maxDist * maxDist;
			for (int dx = -radiusChunks; dx <= radiusChunks; dx++) {
				for (int dz = -radiusChunks; dz <= radiusChunks; dz++) {
					ChunkIndex chunk = index.chunks.get(chunkKey(centerX + dx, centerZ + dz));
					if (chunk == null || chunk.exposed.isEmpty()) {
						continue;
					}
					for (LongIterator it = chunk.exposed.iterator(); it.hasNext();) {
						long packed = it.nextLong();
						BlockPos pos = BlockPos.of(packed);
						double ddx = pos.getX() + 0.5 - eye.x;
						double ddy = pos.getY() + 0.5 - eye.y;
						double ddz = pos.getZ() + 0.5 - eye.z;
						if (ddx * ddx + ddy * ddy + ddz * ddz > maxDistSq) {
							continue;
						}
						if (seen.add(packed)) {
							list.add(packed);
						}
					}
				}
			}
		}
		viewer.sweepList = list;
		viewer.sweepIndex = 0;
		viewer.sweeping = true;
		viewer.lastSweepPos = player.position();
		viewer.lastSweepTick = tickCounter;
		viewer.dirty = false;
	}

	private static void processSweepPos(ServerPlayer player, ServerLevel level, ViewerState viewer,
			Plan current, AntiEspConfig config, long packed) {
		BlockPos pos = BlockPos.of(packed);
		if (!level.isLoaded(pos)) {
			viewer.removeRevealed(pos);
			return;
		}
		BlockState state = level.getBlockState(pos);
		boolean hidden = isHiddenState(current, state);
		if (!hidden) {
			if (viewer.removeRevealed(pos)) {
				removeHiddenAt(level, pos);
			}
			return;
		}
		if (DecoyManager.isDecoyBlock(player, pos)) {
			return;
		}
		boolean visible = isBlockVisible(level, player, pos, config.visibilityMaxDistance);
		boolean revealed = viewer.isRevealed(pos);
		if (visible) {
			if (!revealed) {
				viewer.addRevealed(pos);
				revealBlock(player, level, pos, state, current);
			}
		} else if (revealed) {
			viewer.removeRevealed(pos);
			hideBlock(player, level, pos, state, current);
		}
	}

	private static void revealBlock(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state, Plan current) {
		AntiEspConfig config = current.config;
		BlockState filler = maskStateForReveal(current, pos, state);
		if (filler != null) {
			sendBypassed(player, new ClientboundBlockUpdatePacket(pos, state));
		}
		if (config.hideRealStorage && state.hasBlockEntity()) {
			BlockEntity be = level.getBlockEntity(pos);
			if (be != null && current.hiddenStorageBeTypes.contains(be.getType())) {
				ClientboundBlockEntityDataPacket packet = ClientboundBlockEntityDataPacket.create(be);
				if (packet != null) {
					sendBypassed(player, packet);
				}
			}
		}
	}

	private static void hideBlock(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state, Plan current) {
		AntiEspConfig config = current.config;
		LevelContext context = LevelContext.of(level);
		if (context == null) {
			return;
		}
		BlockState replacement = maskState(current, context, pos.getY(), state);
		if (replacement != null && replacement != state) {
			sendBypassed(player, new ClientboundBlockUpdatePacket(pos, replacement));
		} else if (config.hideRealStorage && state.hasBlockEntity()) {
			// Block states are configured to stay visible, but the storage block
			// entity must be removed from the client while occluded.
			BlockState filler = current.storageFillerOverride != null
					? current.storageFillerOverride
					: autoStorageFiller(context, pos.getY());
			sendBypassed(player, new ClientboundBlockUpdatePacket(pos, filler));
			sendBypassed(player, new ClientboundBlockUpdatePacket(pos, state));
		}
	}

	private static BlockState maskStateForReveal(Plan current, BlockPos pos, BlockState state) {
		AntiEspConfig config = current.config;
		Block block = state.getBlock();
		if (config.hideRealOres && current.oreFillers.containsKey(block)) {
			return current.oreFillers.get(block);
		}
		if (config.hideRealStorage && config.storageMaskBlockStates && current.hiddenStorageBlocks.contains(block)) {
			return current.storageFillerOverride != null ? current.storageFillerOverride : Blocks.STONE.defaultBlockState();
		}
		return null;
	}

	private static boolean isHiddenState(Plan current, BlockState state) {
		if (state == null) {
			return false;
		}
		AntiEspConfig config = current.config;
		Block block = state.getBlock();
		if (config.hideRealOres && current.oreFillers.containsKey(block)) {
			return true;
		}
		return config.hideRealStorage && current.hiddenStorageBlocks.contains(block);
	}

	private static boolean isBlockVisible(ServerLevel level, ServerPlayer player, BlockPos pos, double maxDistance) {
		Vec3 eye = player.getEyePosition();
		double cx = pos.getX() + 0.5;
		double cy = pos.getY() + 0.5;
		double cz = pos.getZ() + 0.5;
		double dx = cx - eye.x;
		double dy = cy - eye.y;
		double dz = cz - eye.z;
		if (dx * dx + dy * dy + dz * dz > (maxDistance + 1.0) * (maxDistance + 1.0)) {
			return false;
		}
		for (Direction dir : Direction.values()) {
			BlockPos neighborPos = pos.relative(dir);
			if (!level.isLoaded(neighborPos)) {
				continue;
			}
			BlockState neighbor = level.getBlockState(neighborPos);
			if (occludes(neighbor)) {
				continue;
			}
			double fx = cx + dir.getStepX() * 0.49;
			double fy = cy + dir.getStepY() * 0.49;
			double fz = cz + dir.getStepZ() * 0.49;
			double fdx = fx - eye.x;
			double fdy = fy - eye.y;
			double fdz = fz - eye.z;
			if (fdx * fdx + fdy * fdy + fdz * fdz > maxDistance * maxDistance) {
				continue;
			}
			if (rayClearToBlock(level, eye, new Vec3(fx, fy, fz), pos)) {
				return true;
			}
		}
		return false;
	}

	private static boolean rayClearToBlock(Level level, Vec3 from, Vec3 to, BlockPos target) {
		double dx = to.x - from.x;
		double dy = to.y - from.y;
		double dz = to.z - from.z;
		int x = (int) Math.floor(from.x);
		int y = (int) Math.floor(from.y);
		int z = (int) Math.floor(from.z);
		int endX = (int) Math.floor(to.x);
		int endY = (int) Math.floor(to.y);
		int endZ = (int) Math.floor(to.z);
		int stepX = dx > 0 ? 1 : (dx < 0 ? -1 : 0);
		int stepY = dy > 0 ? 1 : (dy < 0 ? -1 : 0);
		int stepZ = dz > 0 ? 1 : (dz < 0 ? -1 : 0);
		double tDeltaX = stepX == 0 ? Double.MAX_VALUE : Math.abs(1.0 / dx);
		double tDeltaY = stepY == 0 ? Double.MAX_VALUE : Math.abs(1.0 / dy);
		double tDeltaZ = stepZ == 0 ? Double.MAX_VALUE : Math.abs(1.0 / dz);
		double tMaxX = stepX == 0 ? Double.MAX_VALUE
				: (stepX > 0 ? (x + 1 - from.x) : (from.x - x)) * tDeltaX;
		double tMaxY = stepY == 0 ? Double.MAX_VALUE
				: (stepY > 0 ? (y + 1 - from.y) : (from.y - y)) * tDeltaY;
		double tMaxZ = stepZ == 0 ? Double.MAX_VALUE
				: (stepZ > 0 ? (z + 1 - from.z) : (from.z - z)) * tDeltaZ;
		for (int i = 0; i < 1024; i++) {
			if (x == endX && y == endY && z == endZ) {
				return true;
			}
			if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
				x += stepX;
				tMaxX += tDeltaX;
			} else if (tMaxY <= tMaxZ) {
				y += stepY;
				tMaxY += tDeltaY;
			} else {
				z += stepZ;
				tMaxZ += tDeltaZ;
			}
			if (x == endX && y == endY && z == endZ) {
				return true;
			}
			if (x == target.getX() && y == target.getY() && z == target.getZ()) {
				return true;
			}
			BlockState state = level.getBlockState(new BlockPos(x, y, z));
			if (occludes(state)) {
				return false;
			}
		}
		return true;
	}

	private static boolean occludes(BlockState state) {
		return state != null && (state.canOcclude() || state.hasBlockEntity());
	}

	// ---------------------------------------------------------------------
	// Global per-level index
	// ---------------------------------------------------------------------

	private static void enqueueChunkRegistration(ResourceKey<Level> dimension, int chunkX, int chunkZ, List<Long> positions) {
		LevelIndex index = levelIndex(dimension);
		long[] packed = new long[positions.size()];
		for (int i = 0; i < packed.length; i++) {
			packed[i] = positions.get(i);
		}
		index.chunkEvents.add(new ChunkRegistration(chunkX, chunkZ, packed));
	}

	private static LevelIndex levelIndex(ResourceKey<Level> dimension) {
		return LEVELS.computeIfAbsent(dimension, k -> new LevelIndex());
	}

	private static ViewerState viewer(UUID uuid) {
		return VIEWERS.computeIfAbsent(uuid, ViewerState::new);
	}

	private static void processLevelEvents(ServerLevel level, Plan current, AntiEspConfig config) {
		LevelIndex index = LEVELS.get(level.dimension());
		if (index == null) {
			return;
		}
		ChunkRegistration registration;
		while ((registration = index.chunkEvents.poll()) != null) {
			ChunkIndex chunk = index.chunks.computeIfAbsent(chunkKey(registration.chunkX, registration.chunkZ),
					k -> new ChunkIndex());
			for (long packed : registration.positions) {
				BlockPos pos = BlockPos.of(packed);
				if (!level.isLoaded(pos)) {
					continue;
				}
				BlockState state = level.getBlockState(pos);
				if (!isHiddenState(current, state)) {
					continue;
				}
				addHidden(level, chunk, packed);
			}
			if (chunk.exposed.isEmpty()) {
				index.chunks.remove(chunkKey(registration.chunkX, registration.chunkZ), chunk);
			}
			markViewersDirtyNear(level.dimension(),
					registration.chunkX * 16 + 8.0,
					registration.chunkZ * 16 + 8.0,
					config.visibilityMaxDistance + 16.0);
		}
		Long boxedPos;
		while ((boxedPos = index.changeEvents.poll()) != null) {
			long packed = boxedPos;
			BlockPos pos = BlockPos.of(packed);
			if (!level.isLoaded(pos)) {
				continue;
			}
			BlockState state = level.getBlockState(pos);
			long ck = chunkKey(pos.getX() >> 4, pos.getZ() >> 4);
			ChunkIndex chunk = index.chunks.get(ck);
			if (isHiddenState(current, state)) {
				if (isExposed(level, pos)) {
					if (chunk == null) {
						chunk = index.chunks.computeIfAbsent(ck, k -> new ChunkIndex());
					}
					chunk.exposed.add(packed);
				} else if (chunk != null) {
					chunk.exposed.remove(packed);
				}
			} else if (chunk != null) {
				chunk.exposed.remove(packed);
			}
			if (chunk != null && chunk.exposed.isEmpty()) {
				index.chunks.remove(ck, chunk);
			}
			for (Direction dir : Direction.values()) {
				BlockPos neighborPos = pos.relative(dir);
				long neighborPacked = neighborPos.asLong();
				if (!level.isLoaded(neighborPos)) {
					continue;
				}
				if (!isHiddenState(current, level.getBlockState(neighborPos))) {
					continue;
				}
				long neighborKey = chunkKey(neighborPos.getX() >> 4, neighborPos.getZ() >> 4);
				ChunkIndex neighborChunk = index.chunks.get(neighborKey);
				if (isExposed(level, neighborPos)) {
					if (neighborChunk == null) {
						neighborChunk = index.chunks.computeIfAbsent(neighborKey, k -> new ChunkIndex());
					}
					neighborChunk.exposed.add(neighborPacked);
				} else if (neighborChunk != null) {
					neighborChunk.exposed.remove(neighborPacked);
					if (neighborChunk.exposed.isEmpty()) {
						index.chunks.remove(neighborKey, neighborChunk);
					}
				}
			}
			markViewersDirtyNear(level.dimension(), pos.getX() + 0.5, pos.getZ() + 0.5,
					config.visibilityMaxDistance + 16.0);
		}
	}

	private static void addHidden(ServerLevel level, ChunkIndex chunk, long packed) {
		if (isExposed(level, BlockPos.of(packed))) {
			chunk.exposed.add(packed);
		}
	}

	private static void removeHiddenAt(ServerLevel level, BlockPos pos) {
		LevelIndex index = LEVELS.get(level.dimension());
		if (index == null) {
			return;
		}
		long packed = pos.asLong();
		long ck = chunkKey(pos.getX() >> 4, pos.getZ() >> 4);
		ChunkIndex chunk = index.chunks.get(ck);
		if (chunk != null) {
			chunk.exposed.remove(packed);
			if (chunk.exposed.isEmpty()) {
				index.chunks.remove(ck, chunk);
			}
		}
	}

	private static boolean isExposed(ServerLevel level, BlockPos pos) {
		for (Direction dir : Direction.values()) {
			BlockPos neighborPos = pos.relative(dir);
			if (!level.isLoaded(neighborPos)) {
				continue;
			}
			BlockState neighbor = level.getBlockState(neighborPos);
			if (!occludes(neighbor)) {
				return true;
			}
		}
		return false;
	}

	private static void markViewersDirtyNear(ResourceKey<Level> dimension, double x, double z, double radius) {
		double radiusSq = radius * radius;
		for (ViewerState viewer : VIEWERS.values()) {
			if (!dimension.equals(viewer.dimension)) {
				continue;
			}
			ServerPlayer player = viewer.player;
			if (player == null) {
				continue;
			}
			double dx = player.getX() - x;
			double dz = player.getZ() - z;
			if (dx * dx + dz * dz <= radiusSq) {
				viewer.markDirty();
			}
		}
	}

	private static long chunkKey(int chunkX, int chunkZ) {
		return (((long) chunkX) << 32) | (chunkZ & 0xffffffffL);
	}

	private static Field findField(Class<?> clazz, String name, boolean required) {
		try {
			Field field = clazz.getDeclaredField(name);
			field.setAccessible(true);
			return field;
		} catch (Throwable t) {
			if (required) {
				AntiEspPlugin.LOGGER.log(java.util.logging.Level.WARNING,
						"AntiESP: could not resolve field " + clazz.getName() + "." + name, t);
			}
			return null;
		}
	}

	private static Class<?> findClass(String name) {
		try {
			return Class.forName(name);
		} catch (Throwable t) {
			AntiEspPlugin.LOGGER.log(java.util.logging.Level.WARNING,
					"AntiESP: could not resolve class " + name, t);
			return null;
		}
	}

	static final class LevelContext {
		final PalettedContainerFactory factory;
		final int minY;
		final int sectionsCount;
		final ResourceKey<Level> dimension;

		LevelContext(PalettedContainerFactory factory, int minY, int sectionsCount, ResourceKey<Level> dimension) {
			this.factory = factory;
			this.minY = minY;
			this.sectionsCount = sectionsCount;
			this.dimension = dimension;
		}

		static LevelContext of(Level level) {
			if (level == null) {
				return null;
			}
			PalettedContainerFactory factory = level.palettedContainerFactory();
			if (factory == null) {
				return null;
			}
			return new LevelContext(factory, level.getMinY(), level.getSectionsCount(), level.dimension());
		}
	}

	private static final class ChunkRegistration {
		final int chunkX;
		final int chunkZ;
		final long[] positions;

		ChunkRegistration(int chunkX, int chunkZ, long[] positions) {
			this.chunkX = chunkX;
			this.chunkZ = chunkZ;
			this.positions = positions;
		}
	}

	private static final class ChunkIndex {
		final LongOpenHashSet exposed = new LongOpenHashSet();
	}

	private static final class LevelIndex {
		final Map<Long, ChunkIndex> chunks = new HashMap<>();
		final Queue<ChunkRegistration> chunkEvents = new ConcurrentLinkedQueue<>();
		final Queue<Long> changeEvents = new ConcurrentLinkedQueue<>();
	}

	private static final class ViewerState {
		final UUID id;
		volatile ResourceKey<Level> dimension;
		volatile boolean dirty = true;
		volatile ServerPlayer player;
		final Object revealedLock = new Object();
		final LongOpenHashSet revealed = new LongOpenHashSet();
		final Set<Integer> visibleEntities = ConcurrentHashMap.newKeySet();
		final Set<Integer> hiddenEntities = ConcurrentHashMap.newKeySet();
		Iterator<Integer> hiddenEntityIter;
		Iterator<Integer> visibleEntityIter;
		boolean sweeping;
		ArrayList<Long> sweepList;
		int sweepIndex;
		Vec3 lastSweepPos;
		long lastSweepTick;

		ViewerState(UUID id) {
			this.id = id;
		}

		void resetBlocks() {
			synchronized (revealedLock) {
				revealed.clear();
			}
			sweeping = false;
			sweepList = null;
			sweepIndex = 0;
			lastSweepPos = null;
			dirty = true;
		}

		void reset() {
			resetBlocks();
			hiddenEntities.clear();
			visibleEntities.clear();
			hiddenEntityIter = null;
			visibleEntityIter = null;
		}

		void resetForDimension(ResourceKey<Level> dimension) {
			if (this.dimension == null) {
				// Viewer state may be created by a packet handler before the first tick;
				// preserve entity tracking from that first dimension.
				this.dimension = dimension;
				return;
			}
			this.dimension = dimension;
			reset();
		}

		void markDirty() {
			dirty = true;
		}

		boolean isRevealed(BlockPos pos) {
			synchronized (revealedLock) {
				return revealed.contains(pos.asLong());
			}
		}

		void addRevealed(BlockPos pos) {
			synchronized (revealedLock) {
				revealed.add(pos.asLong());
			}
		}

		boolean removeRevealed(BlockPos pos) {
			synchronized (revealedLock) {
				return revealed.remove(pos.asLong());
			}
		}

		void clearRevealedInChunk(int chunkX, int chunkZ) {
			synchronized (revealedLock) {
				if (revealed.isEmpty()) {
					return;
				}
				LongOpenHashSet kept = new LongOpenHashSet(revealed.size());
				for (LongIterator it = revealed.iterator(); it.hasNext();) {
					long packed = it.nextLong();
					if ((BlockPos.getX(packed) >> 4) != chunkX || (BlockPos.getZ(packed) >> 4) != chunkZ) {
						kept.add(packed);
					}
				}
				revealed.clear();
				revealed.addAll(kept);
			}
		}

		long[] snapshotRevealed() {
			synchronized (revealedLock) {
				return revealed.toLongArray();
			}
		}
	}

	private static final class Plan {
		final AntiEspConfig config;
		final Map<Block, BlockState> oreFillers;
		final Set<Block> hiddenStorageBlocks;
		final Set<BlockEntityType<?>> hiddenStorageBeTypes;
		final BlockState storageFillerOverride;

		private Plan(AntiEspConfig config, Map<Block, BlockState> oreFillers, Set<Block> hiddenStorageBlocks,
				Set<BlockEntityType<?>> hiddenStorageBeTypes, BlockState storageFillerOverride) {
			this.config = config;
			this.oreFillers = oreFillers;
			this.hiddenStorageBlocks = hiddenStorageBlocks;
			this.hiddenStorageBeTypes = hiddenStorageBeTypes;
			this.storageFillerOverride = storageFillerOverride;
		}

		static Plan empty(AntiEspConfig config) {
			return new Plan(config, Collections.emptyMap(), Collections.emptySet(), Collections.emptySet(), null);
		}

		static Plan build(AntiEspConfig config) {
			BlockState oreOverride = "auto".equals(config.oreMaskFiller) ? null : resolveFiller(config.oreMaskFiller);
			Map<Block, BlockState> ores = new HashMap<>();
			if (config.hiddenOreTypes != null) {
				for (String raw : config.hiddenOreTypes) {
					Block block = DecoyUtil.block(raw);
					if (block == null) {
						continue;
					}
					BlockState filler = oreOverride != null ? oreOverride : autoOreFiller(block);
					if (filler != null) {
						ores.put(block, filler);
					}
				}
			}
			Set<Block> storageBlocks = new HashSet<>();
			Set<BlockEntityType<?>> storageBeTypes = new HashSet<>();
			if (config.hiddenStorageTypes != null) {
				for (String raw : config.hiddenStorageTypes) {
					Block block = DecoyUtil.block(raw);
					if (block == null) {
						continue;
					}
					storageBlocks.add(block);
					BlockEntityType<?> beType = DecoyUtil.blockEntityTypeFor(block);
					if (beType != null) {
						storageBeTypes.add(beType);
					}
				}
			}
			BlockState storageOverride = "auto".equals(config.storageMaskFiller) ? null : resolveFiller(config.storageMaskFiller);
			return new Plan(config,
					Collections.unmodifiableMap(ores),
					Collections.unmodifiableSet(storageBlocks),
					Collections.unmodifiableSet(storageBeTypes),
					storageOverride);
		}
	}
}

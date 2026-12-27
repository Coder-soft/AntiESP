package org.codersoft.antiesp.paper;

import io.netty.buffer.Unpooled;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Masks real ores and storage blocks/block entities out of clientbound packets
 * while letting marked decoy packets pass through unchanged.
 */
public final class BlockMasker {
	private static final Field PCD_BUFFER_FIELD = findField(ClientboundLevelChunkPacketData.class, "buffer", true);
	private static final Field PCD_BLOCK_ENTITIES_FIELD = findField(ClientboundLevelChunkPacketData.class, "blockEntitiesData", true);
	private static final Field PCD_EXTRA_PACKETS_FIELD = findField(ClientboundLevelChunkPacketData.class, "extraPackets", false);
	private static final Class<?> BE_INFO_CLASS = findClass("net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData$BlockEntityInfo");
	private static final Field BE_INFO_TYPE_FIELD = BE_INFO_CLASS == null ? null : findField(BE_INFO_CLASS, "type", true);
	private static final Field SECTION_POS_FIELD = findField(ClientboundSectionBlocksUpdatePacket.class, "sectionPos", true);
	private static final Field POSITIONS_FIELD = findField(ClientboundSectionBlocksUpdatePacket.class, "positions", true);
	private static final Field STATES_FIELD = findField(ClientboundSectionBlocksUpdatePacket.class, "states", true);
	private static volatile Plan plan = Plan.empty(new AntiEspConfig());
	private static volatile long lastErrorLog;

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
	}

	public static Packet<?> process(LevelContext context, Packet<?> packet) {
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
		if (!config.enabled || (!config.hideRealOres && !config.hideRealStorage)) {
			return packet;
		}
		try {
			if (packet instanceof ClientboundBlockEntityDataPacket blockEntity) {
				if (config.hideRealStorage && current.hiddenStorageBeTypes.contains(blockEntity.getType())) {
					return null;
				}
				return packet;
			}
			if (context == null) {
				return packet;
			}
			if (packet instanceof ClientboundLevelChunkWithLightPacket chunk) {
				return maskChunkPacket(context, chunk, current);
			}
			if (packet instanceof ClientboundBlockUpdatePacket update) {
				BlockState replacement = maskState(current, context, update.getPos().getY(), update.getBlockState());
				if (replacement != null && replacement != update.getBlockState()) {
					return new ClientboundBlockUpdatePacket(update.getPos(), replacement);
				}
				return packet;
			}
			if (packet instanceof ClientboundSectionBlocksUpdatePacket section) {
				maskSectionPacket(current, context, section);
				return packet;
			}
		} catch (Throwable t) {
			logMaskError(t);
		}
		return packet;
	}

	private static Packet<?> maskChunkPacket(LevelContext context, ClientboundLevelChunkWithLightPacket packet, Plan current) {
		AntiEspConfig config = current.config;
		boolean maskOres = config.hideRealOres && !current.oreFillers.isEmpty();
		boolean maskStorage = config.hideRealStorage && config.storageMaskBlockStates && !current.hiddenStorageBlocks.isEmpty();
		boolean filterBe = config.hideRealStorage && !current.hiddenStorageBeTypes.isEmpty();
		if (!maskOres && !maskStorage && !filterBe) {
			return packet;
		}
		ClientboundLevelChunkPacketData data = packet.getChunkData();
		if (data == null) {
			return packet;
		}
		if ((maskOres || maskStorage) && PCD_BUFFER_FIELD != null) {
			rewriteChunkBuffer(context, data, current, maskOres, maskStorage);
		}
		if (filterBe) {
			filterBlockEntities(data, current);
		}
		return packet;
	}

	private static void rewriteChunkBuffer(LevelContext context, ClientboundLevelChunkPacketData data, Plan current,
			boolean maskOres, boolean maskStorage) {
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
				return maskStorage && current.hiddenStorageBlocks.contains(block);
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
							BlockState replacement = maskState(current, context, baseY + y, state, maskOres, maskStorage);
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

	private static void maskSectionPacket(Plan current, LevelContext context, ClientboundSectionBlocksUpdatePacket packet) {
		if (SECTION_POS_FIELD == null || POSITIONS_FIELD == null || STATES_FIELD == null) {
			return;
		}
		AntiEspConfig config = current.config;
		boolean maskOres = config.hideRealOres && !current.oreFillers.isEmpty();
		boolean maskStorage = config.hideRealStorage && config.storageMaskBlockStates && !current.hiddenStorageBlocks.isEmpty();
		if (!maskOres && !maskStorage) {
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
				for (int i = 0; i < states.length; i++) {
					BlockState state = states[i];
					if (state == null) {
						continue;
					}
					int y = sectionPos.relativeToBlockY(positions[i]);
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

	private static void logMaskError(Throwable t) {
		long now = System.currentTimeMillis();
		if (now - lastErrorLog > 10_000L) {
			lastErrorLog = now;
			AntiEspPlugin.LOGGER.log(java.util.logging.Level.WARNING, "AntiESP: failed to mask packet", t);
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

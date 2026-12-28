package org.codersoft.antiesp.paper;

import com.google.common.collect.LinkedHashMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.logging.Level;

/** Cross-version protocol and registry helpers shared by the decoy types. */
final class DecoyUtil {
	private static final Constructor<ClientboundBlockEntityDataPacket> BE_DATA_CTOR = resolveBeDataConstructor();
	private static final Object BLOCK_ENTITY_REGISTRY = resolveBlockEntityRegistry();
	private static final Method BE_GET_OPTIONAL = resolveRegistryMethod(BLOCK_ENTITY_REGISTRY, "getOptional", Identifier.class);
	private static final Method BE_GET_KEY = resolveRegistryMethod(BLOCK_ENTITY_REGISTRY, "getKey", Object.class);
	private static boolean warnedBeData;

	private static Object resolveBlockEntityRegistry() {
		try {
			// Paper's plugin remapper rewrites the field descriptor of
			// BuiltInRegistries.BLOCK_ENTITY_TYPE to IdMap even though the runtime
			// field is typed Registry, causing NoSuchFieldError. Look it up by name
			// instead so the descriptor is never baked into the plugin bytecode.
			Field field = BuiltInRegistries.class.getDeclaredField("BLOCK_ENTITY_TYPE");
			field.setAccessible(true);
			return field.get(null);
		} catch (Throwable t) {
			AntiEspPlugin.LOGGER.log(Level.WARNING, "AntiESP: could not resolve block entity type registry", t);
			return null;
		}
	}

	private static Method resolveRegistryMethod(Object registry, String name, Class<?>... params) {
		if (registry == null) {
			return null;
		}
		try {
			Method method = registry.getClass().getMethod(name, params);
			method.setAccessible(true);
			return method;
		} catch (Throwable t) {
			AntiEspPlugin.LOGGER.log(Level.WARNING, "AntiESP: could not resolve registry method " + name, t);
			return null;
		}
	}

	@SuppressWarnings("unchecked")
	private static BlockEntityType<?> blockEntityTypeById(Identifier id) {
		if (BLOCK_ENTITY_REGISTRY == null || BE_GET_OPTIONAL == null || id == null) {
			return null;
		}
		try {
			Optional<BlockEntityType<?>> result =
					(Optional<BlockEntityType<?>>) BE_GET_OPTIONAL.invoke(BLOCK_ENTITY_REGISTRY, id);
			return result == null ? null : result.orElse(null);
		} catch (Throwable t) {
			AntiEspPlugin.LOGGER.log(Level.WARNING, "AntiESP: block entity type lookup failed for " + id, t);
			return null;
		}
	}

	private static Identifier blockEntityTypeKey(BlockEntityType<?> type) {
		if (BLOCK_ENTITY_REGISTRY == null || BE_GET_KEY == null || type == null) {
			return null;
		}
		try {
			return (Identifier) BE_GET_KEY.invoke(BLOCK_ENTITY_REGISTRY, type);
		} catch (Throwable t) {
			return null;
		}
	}

	static final class StorageSpec {
		final BlockState state;
		final BlockEntityType<?> type;

		StorageSpec(BlockState state, BlockEntityType<?> type) {
			this.state = state;
			this.type = type;
		}
	}

	private DecoyUtil() {
	}

	@SuppressWarnings("unchecked")
	private static Constructor<ClientboundBlockEntityDataPacket> resolveBeDataConstructor() {
		try {
			Constructor<?> ctor = ClientboundBlockEntityDataPacket.class.getDeclaredConstructor(
					BlockPos.class, BlockEntityType.class, CompoundTag.class);
			ctor.setAccessible(true);
			return (Constructor<ClientboundBlockEntityDataPacket>) ctor;
		} catch (Throwable t) {
			AntiEspPlugin.LOGGER.log(Level.WARNING, "AntiESP: could not resolve block entity data packet constructor", t);
			return null;
		}
	}

	static Identifier parseId(String raw) {
		if (raw == null) {
			return null;
		}
		String value = raw.trim().toLowerCase(Locale.ROOT);
		if (value.isEmpty()) {
			return null;
		}
		if (!value.contains(":")) {
			value = "minecraft:" + value;
		}
		return Identifier.tryParse(value);
	}

	static EntityType<?> itemEntityType() {
		return entityType("minecraft:item");
	}

	static EntityType<?> entityType(String raw) {
		Identifier id = parseId(raw);
		if (id == null) {
			return null;
		}
		return BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
	}

	static Block block(String raw) {
		Identifier id = parseId(raw);
		if (id == null) {
			return null;
		}
		return BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
	}

	static Item item(String raw) {
		Identifier id = parseId(raw);
		if (id == null) {
			return null;
		}
		return BuiltInRegistries.ITEM.getOptional(id).orElse(null);
	}

	static BlockEntityType<?> blockEntityTypeFor(Block block) {
		Identifier blockId = BuiltInRegistries.BLOCK.getKey(block);
		if (blockId == null) {
			return null;
		}
		BlockState state = block.defaultBlockState();
		if (!state.hasBlockEntity()) {
			return null;
		}
		BlockEntityType<?> type = blockEntityTypeById(blockId);
		if (type == null && blockId.getPath().endsWith("_shulker_box")) {
			Identifier shulkerId = Identifier.fromNamespaceAndPath(blockId.getNamespace(), "shulker_box");
			type = blockEntityTypeById(shulkerId);
		}
		if (type == null || !type.isValid(state)) {
			type = null;
			if (BLOCK_ENTITY_REGISTRY instanceof Iterable<?> iterable) {
				for (Object candidate : iterable) {
					if (candidate instanceof BlockEntityType<?> beType && beType.isValid(state)) {
						type = beType;
						break;
					}
				}
			}
		}
		return type;
	}

	static ClientboundBlockEntityDataPacket blockEntityDataPacket(BlockPos pos, BlockEntityType<?> type, CompoundTag tag) {
		if (BE_DATA_CTOR == null) {
			return null;
		}
		try {
			return BE_DATA_CTOR.newInstance(pos, type, tag);
		} catch (Throwable t) {
			if (!warnedBeData) {
				warnedBeData = true;
				AntiEspPlugin.LOGGER.log(Level.WARNING, "AntiESP: could not build block entity data packet", t);
			}
			return null;
		}
	}

	static CompoundTag storageTag(BlockPos pos, BlockEntityType<?> type, AntiEspConfig config, Random random) {
		CompoundTag tag = new CompoundTag();
		Identifier typeId = blockEntityTypeKey(type);
		if (typeId != null) {
			tag.putString("id", typeId.toString());
		}
		tag.putInt("x", pos.getX());
		tag.putInt("y", pos.getY());
		tag.putInt("z", pos.getZ());
		if (config.fakeStorageIncludeItems && config.storageLootItems != null && !config.storageLootItems.isEmpty()) {
			int min = config.fakeStorageItemCountMin;
			int max = Math.max(min, config.fakeStorageItemCountMax);
			int count = max > min ? min + random.nextInt(max - min + 1) : min;
			if (count > 0) {
				ListTag items = new ListTag();
				for (int i = 0; i < count; i++) {
					String raw = config.storageLootItems.get(random.nextInt(config.storageLootItems.size()));
					Identifier itemId = parseId(raw);
					if (itemId == null) {
						continue;
					}
					Item item = BuiltInRegistries.ITEM.getOptional(itemId).orElse(null);
					if (item == null) {
						continue;
					}
					Identifier actualId = BuiltInRegistries.ITEM.getKey(item);
					if (actualId == null) {
						continue;
					}
					CompoundTag entry = new CompoundTag();
					entry.putString("id", actualId.toString());
					entry.putInt("count", 1 + random.nextInt(16));
					items.add(entry);
				}
				if (!items.isEmpty()) {
					tag.put("Items", items);
				}
			}
		}
		return tag;
	}

	static ItemStack randomItemStack(AntiEspConfig config, Random random) {
		List<String> types = config.itemTypes;
		if (types == null || types.isEmpty()) {
			return ItemStack.EMPTY;
		}
		for (int attempt = 0; attempt < types.size(); attempt++) {
			String raw = types.get(random.nextInt(types.size()));
			Item item = item(raw);
			if (item == null) {
				continue;
			}
			int min = config.fakeItemStackCountMin;
			int max = Math.max(min, config.fakeItemStackCountMax);
			int count = max > min ? min + random.nextInt(max - min + 1) : min;
			return new ItemStack(item, Math.max(1, Math.min(64, count)));
		}
		return ItemStack.EMPTY;
	}

	static EntityType<?> randomMobType(AntiEspConfig config, Random random, ServerLevel level) {
		List<String> types = config.mobTypes;
		if (types == null || types.isEmpty()) {
			return null;
		}
		ResourceKey<net.minecraft.world.level.Level> dimension = level.dimension();
		boolean peaceful = level.getDifficulty() == Difficulty.PEACEFUL;
		// Prefer mobs that belong in the current dimension; fall back to the full
		// configured list if none match so custom configs still produce decoys.
		EntityType<?> type = pickMobType(config, random, dimension, peaceful, true);
		return type != null ? type : pickMobType(config, random, dimension, peaceful, false);
	}

	private static EntityType<?> pickMobType(AntiEspConfig config, Random random,
			ResourceKey<net.minecraft.world.level.Level> dimension, boolean peaceful, boolean enforceDimension) {
		List<String> types = config.mobTypes;
		EntityType<?> playerType = EntityType.PLAYER;
		for (int attempt = 0; attempt < types.size(); attempt++) {
			String raw = types.get(random.nextInt(types.size()));
			EntityType<?> type = entityType(raw);
			if (type == null || type == playerType) {
				continue;
			}
			if (type.getCategory() == MobCategory.MISC) {
				continue;
			}
			if (config.mobInvisible && hasVisibleEyes(type)) {
				continue;
			}
			// Hostile decoys cannot exist on peaceful servers; 26.2+ clients skip
			// them during entity creation, so filter them on the server instead.
			if (peaceful && !type.isAllowedInPeaceful()) {
				continue;
			}
			if (enforceDimension && !fitsDimension(type, dimension)) {
				continue;
			}
			return type;
		}
		return null;
	}

	private static boolean fitsDimension(EntityType<?> type, ResourceKey<net.minecraft.world.level.Level> dimension) {
		Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
		if (id == null) {
			return true;
		}
		boolean netherOnly = switch (id.getPath()) {
			case "blaze", "piglin", "piglin_brute", "hoglin", "zoglin", "zombified_piglin",
					"ghast", "magma_cube", "strider", "wither_skeleton" -> true;
			default -> false;
		};
		boolean endOnly = switch (id.getPath()) {
			case "enderman", "endermite", "shulker", "ender_dragon" -> true;
			default -> false;
		};
		if (netherOnly) {
			return net.minecraft.world.level.Level.NETHER.equals(dimension);
		}
		if (endOnly) {
			return net.minecraft.world.level.Level.END.equals(dimension);
		}
		return true;
	}

	// Spider/cave spider/enderman/phantom/breeze eye layers render even when the
	// entity is invisible, which would reveal a decoy to normal clients.
	private static boolean hasVisibleEyes(EntityType<?> type) {
		Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
		if (id == null) {
			return false;
		}
		return switch (id.getPath()) {
			case "spider", "cave_spider", "enderman", "phantom", "breeze" -> true;
			default -> false;
		};
	}

	static BlockState randomBlockState(AntiEspConfig config, Random random) {
		List<String> types = config.blockTypes;
		if (types == null || types.isEmpty()) {
			return null;
		}
		for (int attempt = 0; attempt < types.size(); attempt++) {
			String raw = types.get(random.nextInt(types.size()));
			Block block = block(raw);
			if (block == null) {
				continue;
			}
			BlockState state = block.defaultBlockState();
			if (state.isAir() || !state.isSolidRender()) {
				continue;
			}
			return state;
		}
		return null;
	}

	static StorageSpec randomStorageSpec(AntiEspConfig config, Random random) {
		List<String> types = config.storageTypes;
		if (types == null || types.isEmpty()) {
			return null;
		}
		for (int attempt = 0; attempt < types.size(); attempt++) {
			String raw = types.get(random.nextInt(types.size()));
			Block block = block(raw);
			if (block == null) {
				continue;
			}
			BlockState state = block.defaultBlockState();
			if (!state.hasBlockEntity()) {
				continue;
			}
			BlockEntityType<?> type = blockEntityTypeFor(block);
			if (type == null) {
				continue;
			}
			return new StorageSpec(state, type);
		}
		return null;
	}

	static GameProfile createProfile(UUID uuid, String name, AntiEspConfig config, Random random) {
		LinkedHashMultimap<String, Property> properties = LinkedHashMultimap.create();
		List<String> skins = config.skinTextures;
		if (skins != null && !skins.isEmpty()) {
			int attempts = Math.min(skins.size(), 8);
			for (int attempt = 0; attempt < attempts; attempt++) {
				String raw = skins.get(random.nextInt(skins.size()));
				if (raw == null) {
					continue;
				}
				int separator = raw.indexOf('|');
				String value = (separator >= 0 ? raw.substring(0, separator) : raw).trim();
				String signature = separator >= 0 ? raw.substring(separator + 1).trim() : "";
				if (value.isEmpty()) {
					continue;
				}
				Property property = signature.isEmpty()
						? new Property("textures", value)
						: new Property("textures", value, signature);
				properties.put("textures", property);
				break;
			}
		}
		return new GameProfile(uuid, name, new PropertyMap(properties));
	}

	@SuppressWarnings("unchecked")
	static List<AttributeInstance> mobAttributes(EntityType<?> type, float health) {
		try {
			AttributeSupplier supplier = DefaultAttributes.getSupplier(
					(EntityType<? extends LivingEntity>) type);
			return buildAttributes(supplier, health);
		} catch (Throwable t) {
			return List.of();
		}
	}

	static List<AttributeInstance> playerAttributes(float health) {
		try {
			return buildAttributes(Player.createAttributes().build(), health);
		} catch (Throwable t) {
			return List.of();
		}
	}

	private static List<AttributeInstance> buildAttributes(AttributeSupplier supplier, float health) {
		List<AttributeInstance> attributes = new ArrayList<>();
		for (Attribute attribute : BuiltInRegistries.ATTRIBUTE) {
			if (attribute == null || !attribute.isClientSyncable()) {
				continue;
			}
			Holder<Attribute> holder = BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attribute);
			if (!supplier.hasAttribute(holder)) {
				continue;
			}
			AttributeInstance instance = new AttributeInstance(holder, instanceRef -> {
			});
			double base = holder.equals(Attributes.MAX_HEALTH)
					? health
					: supplier.getBaseValue(holder);
			instance.setBaseValue(base);
			attributes.add(instance);
		}
		return attributes;
	}

	static void sendAttributes(ServerPlayer viewer, int entityId, List<AttributeInstance> attributes) {
		if (attributes != null && !attributes.isEmpty()) {
			DecoyPackets.send(viewer, new ClientboundUpdateAttributesPacket(entityId, attributes));
		}
	}

	static Double findPlayerSpawnGroundY(ServerLevel level, double x, double z, double viewerY,
			double minHeight, double maxHeight) {
		int bx = Mth.floor(x);
		int bz = Mth.floor(z);
		int levelMin = level.getMinY();
		int levelMax = level.getMaxY();
		int lowRel = Mth.floor(viewerY + Math.min(minHeight, maxHeight));
		int highRel = Mth.floor(viewerY + Math.max(minHeight, maxHeight));
		int nearTop = Math.min(levelMax, Mth.floor(viewerY + 3.0));
		int nearBottom = Math.max(levelMin, lowRel);
		for (int by = nearTop; by >= nearBottom; by--) {
			if (isGround(level, new BlockPos(bx, by, bz))) {
				return (double) (by + 1);
			}
		}
		int farTop = Math.min(levelMax, highRel);
		int farBottom = Math.max(levelMin, Mth.floor(viewerY + 4.0));
		for (int by = farTop; by >= farBottom; by--) {
			if (isGround(level, new BlockPos(bx, by, bz))) {
				return (double) (by + 1);
			}
		}
		return null;
	}

	static Double findStepGroundY(ServerLevel level, double x, double z, double currentY, double maxStep) {
		int bx = Mth.floor(x);
		int bz = Mth.floor(z);
		int top = Mth.floor(currentY + maxStep);
		int bottom = Mth.floor(currentY - maxStep);
		for (int by = top; by >= bottom; by--) {
			if (isGround(level, new BlockPos(bx, by, bz))) {
				return (double) (by + 1);
			}
		}
		return null;
	}

	static boolean isGround(ServerLevel level, BlockPos pos) {
		if (!level.isLoaded(pos)) {
			return false;
		}
		BlockPos up1 = pos.above();
		BlockPos up2 = up1.above();
		if (!level.isLoaded(up1) || !level.isLoaded(up2)) {
			return false;
		}
		BlockState state = level.getBlockState(pos);
		if (!state.isSolidRender()) {
			return false;
		}
		return level.getBlockState(up1).isAir() && level.getBlockState(up2).isAir();
	}

	static double randomRange(Random random, double a, double b) {
		if (b < a) {
			double tmp = a;
			a = b;
			b = tmp;
		}
		if (b == a) {
			return a;
		}
		return a + random.nextDouble() * (b - a);
	}

	static int randomRangeInt(Random random, int a, int b) {
		if (b < a) {
			int tmp = a;
			a = b;
			b = tmp;
		}
		if (b == a) {
			return a;
		}
		return a + random.nextInt(b - a + 1);
	}
}

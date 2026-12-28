package org.codersoft.antiesp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class AntiEspConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("antiesp.json");

	private static final List<String> DEFAULT_PREFIXES = List.of(
			"Alex", "Aiden", "Ari", "Ash", "Ben", "Blake", "Cal", "Cam", "Casey", "Chris",
			"Cody", "Dan", "Dev", "Drew", "Eli", "Ember", "Evan", "Finn", "Gray", "Haru",
			"Hayden", "Ian", "Ivy", "Jace", "Jade", "Jake", "Jay", "Jesse", "Kai", "Kane",
			"Kira", "Leo", "Liam", "Luca", "Mason", "Max", "Mia", "Milo", "Nate", "Nico",
			"Noah", "Nora", "Oli", "Owen", "Quinn", "Reese", "Remy", "Robin", "Ryan", "Sam",
			"Sage", "Sky", "Sora", "Theo", "Toby", "Tyler", "Vale", "Vik", "Will", "Zane"
	);
	private static final List<String> DEFAULT_SUFFIXES = List.of(
			"", "_", "x", "XD", "_YT", "_MC", "Plays", "Gaming", "Craft", "PvP", "Boi", "Kid",
			"Man", "Wolf", "Fox", "Cat", "Bee", "Oak", "Stone", "Moon", "Star", "Rain", "Fire",
			"Frost", "Storm", "Byte", "Clutch", "Sniper", "Vibe", "Zen", "404", "77", "21", "99"
	);
	private static final List<String> DEFAULT_MOB_TYPES = List.of(
			"minecraft:zombie", "minecraft:skeleton", "minecraft:creeper", "minecraft:zombie_villager",
			"minecraft:drowned", "minecraft:witch", "minecraft:pillager", "minecraft:vindicator",
			"minecraft:blaze", "minecraft:slime", "minecraft:silverfish", "minecraft:zombified_piglin",
			"minecraft:piglin", "minecraft:hoglin", "minecraft:cow", "minecraft:pig",
			"minecraft:sheep", "minecraft:chicken", "minecraft:wolf", "minecraft:cat",
			"minecraft:horse", "minecraft:villager", "minecraft:goat", "minecraft:fox",
			"minecraft:rabbit"
	);
	// Previous default list; migrated automatically on load because spider/enderman
	// render eye layers even while invisible and reveal the decoy to normal clients.
	private static final List<String> LEGACY_DEFAULT_MOB_TYPES = List.of(
			"minecraft:zombie", "minecraft:skeleton", "minecraft:creeper", "minecraft:spider",
			"minecraft:enderman", "minecraft:zombie_villager", "minecraft:drowned", "minecraft:witch",
			"minecraft:pillager", "minecraft:vindicator", "minecraft:blaze", "minecraft:slime",
			"minecraft:silverfish", "minecraft:zombified_piglin", "minecraft:piglin", "minecraft:hoglin",
			"minecraft:cow", "minecraft:pig", "minecraft:sheep", "minecraft:chicken", "minecraft:wolf",
			"minecraft:cat", "minecraft:horse"
	);
	private static final List<String> DEFAULT_ITEM_TYPES = List.of(
			"minecraft:diamond", "minecraft:emerald", "minecraft:gold_ingot", "minecraft:iron_ingot",
			"minecraft:ancient_debris", "minecraft:netherite_scrap", "minecraft:enchanted_golden_apple",
			"minecraft:ender_pearl", "minecraft:diamond_sword", "minecraft:diamond_pickaxe",
			"minecraft:totem_of_undying", "minecraft:elytra", "minecraft:shulker_shell", "minecraft:nether_star"
	);
	private static final List<String> DEFAULT_BLOCK_TYPES = List.of(
			"minecraft:coal_ore", "minecraft:iron_ore", "minecraft:copper_ore", "minecraft:gold_ore",
			"minecraft:redstone_ore", "minecraft:lapis_ore", "minecraft:diamond_ore", "minecraft:emerald_ore",
			"minecraft:deepslate_coal_ore", "minecraft:deepslate_iron_ore", "minecraft:deepslate_copper_ore",
			"minecraft:deepslate_gold_ore", "minecraft:deepslate_redstone_ore", "minecraft:deepslate_lapis_ore",
			"minecraft:deepslate_diamond_ore", "minecraft:deepslate_emerald_ore", "minecraft:ancient_debris",
			"minecraft:nether_gold_ore", "minecraft:nether_quartz_ore"
	);
	private static final List<String> DEFAULT_STORAGE_TYPES = List.of(
			"minecraft:chest", "minecraft:barrel", "minecraft:furnace", "minecraft:blast_furnace",
			"minecraft:smoker", "minecraft:hopper", "minecraft:dispenser", "minecraft:dropper",
			"minecraft:brewing_stand", "minecraft:ender_chest", "minecraft:shulker_box",
			"minecraft:trapped_chest"
	);
	private static final List<String> DEFAULT_HIDDEN_STORAGE_TYPES = List.of(
			"minecraft:chest", "minecraft:trapped_chest",
			"minecraft:copper_chest", "minecraft:exposed_copper_chest",
			"minecraft:weathered_copper_chest", "minecraft:oxidized_copper_chest",
			"minecraft:waxed_copper_chest", "minecraft:waxed_exposed_copper_chest",
			"minecraft:waxed_weathered_copper_chest", "minecraft:waxed_oxidized_copper_chest",
			"minecraft:barrel", "minecraft:furnace", "minecraft:blast_furnace", "minecraft:smoker",
			"minecraft:hopper", "minecraft:dispenser", "minecraft:dropper",
			"minecraft:brewing_stand", "minecraft:ender_chest",
			"minecraft:chiseled_bookshelf", "minecraft:crafter", "minecraft:decorated_pot",
			"minecraft:shulker_box", "minecraft:white_shulker_box", "minecraft:orange_shulker_box",
			"minecraft:magenta_shulker_box", "minecraft:light_blue_shulker_box",
			"minecraft:yellow_shulker_box", "minecraft:lime_shulker_box", "minecraft:pink_shulker_box",
			"minecraft:gray_shulker_box", "minecraft:light_gray_shulker_box",
			"minecraft:cyan_shulker_box", "minecraft:purple_shulker_box", "minecraft:blue_shulker_box",
			"minecraft:brown_shulker_box", "minecraft:green_shulker_box", "minecraft:red_shulker_box",
			"minecraft:black_shulker_box",
			"minecraft:acacia_shelf", "minecraft:bamboo_shelf", "minecraft:birch_shelf",
			"minecraft:cherry_shelf", "minecraft:crimson_shelf", "minecraft:dark_oak_shelf",
			"minecraft:jungle_shelf", "minecraft:mangrove_shelf", "minecraft:oak_shelf",
			"minecraft:pale_oak_shelf", "minecraft:poplar_shelf", "minecraft:spruce_shelf",
			"minecraft:warped_shelf"
	);
	private static final List<String> DEFAULT_STORAGE_LOOT = List.of(
			"minecraft:diamond", "minecraft:iron_ingot", "minecraft:gold_ingot", "minecraft:emerald",
			"minecraft:redstone", "minecraft:lapis_lazuli", "minecraft:coal", "minecraft:copper_ingot",
			"minecraft:ancient_debris", "minecraft:netherite_scrap", "minecraft:enchanted_book",
			"minecraft:golden_apple", "minecraft:ender_pearl", "minecraft:arrow"
	);

	// Global
	public volatile boolean enabled = true;

	// Player decoys
	public boolean playersEnabled = true;
	public int decoysPerPlayer = 48;
	public double minRadius = 2.5;
	public double nearRadius = 7.0;
	public double farRadius = 15.0;
	public double radius = 24.0;
	public double nearWeight = 0.35;
	public double midWeight = 0.35;
	public double farWeight = 0.30;
	public double minHeight = -6.0;
	public double maxHeight = 10.0;
	public double sideBySideChance = 0.35;
	public int sideBySideMinCount = 2;
	public int sideBySideMaxCount = 5;
	public double sideBySideSpacing = 0.7;
	public double sideBySideSpacingJitter = 0.15;
	public double sideBySideHeightJitter = 0.35;
	public double sideBySideRadiusJitter = 0.35;
	public boolean invisible = true;
	public boolean listed = false;
	public int updateIntervalTicks = 2;
	public double orbitSpeed = 0.45;
	public double orbitSpeedVariance = 0.55;
	public double stationaryChance = 0.35;
	public double stationaryDriftRadius = 0.75;
	public double orbitRadiusAmplitude = 2.5;
	public double orbitRadiusFrequencyMin = 0.15;
	public double orbitRadiusFrequencyMax = 0.60;
	public double bobAmplitudeMin = 0.15;
	public double bobAmplitudeMax = 0.80;
	public double bobFrequencyMin = 0.6;
	public double bobFrequencyMax = 2.2;
	public float pitchJitter = 8.0F;
	public float pitchMin = -60.0F;
	public float pitchMax = 60.0F;
	public float playerHealth = 20.0F;
	public double crouchChance = 0.20;
	public int crouchToggleMinTicks = 60;
	public int crouchToggleMaxTicks = 300;
	public int actionIntervalMinTicks = 40;
	public int actionIntervalMaxTicks = 240;
	public double offhandSwingChance = 0.25;
	public int latencyMin = 15;
	public int latencyMax = 235;
	public double adventureChance = 0.125;
	public int skinPartsMin = 0;
	public int skinPartsMax = 127;
	public int skinPartsRequiredMask = 64;
	public double nameNumberChance = 0.25;
	public int nameMaxLength = 16;
	public List<String> namePrefixes = new ArrayList<>(DEFAULT_PREFIXES);
	public List<String> nameSuffixes = new ArrayList<>(DEFAULT_SUFFIXES);
	public int spawnBatchPerTick = 8;
	public int decoyLifetimeSeconds = 0;

	// Fake mobs
	public boolean fakeMobsEnabled = true;
	public int fakeMobsPerPlayer = 16;
	public List<String> mobTypes = new ArrayList<>(DEFAULT_MOB_TYPES);
	public boolean mobInvisible = true;
	public float mobHealth = 20.0F;
	public double mobMinRadius = 2.0;
	public double mobRadius = 20.0;
	public double mobMinHeight = -5.0;
	public double mobMaxHeight = 10.0;
	public double mobOrbitSpeed = 0.25;
	public double mobOrbitSpeedVariance = 0.55;
	public double mobOrbitRadiusAmplitude = 1.5;
	public double mobBobAmplitude = 0.3;
	public double mobBobFrequency = 0.5;
	public float mobPitchJitter = 10.0F;
	public float mobPitchMin = -60.0F;
	public float mobPitchMax = 60.0F;
	public int mobUpdateIntervalTicks = 2;
	public int mobSpawnBatchPerTick = 4;
	public int mobLifetimeSeconds = 0;
	public int mobResendTicks = 0;
	public boolean mobWander = true;
	public boolean mobGroundSnap = true;
	public double mobWanderSpeed = 0.12;
	public double mobWanderRadius = 6.0;
	public double mobPauseChance = 0.35;
	public int mobPauseMinTicks = 20;
	public int mobPauseMaxTicks = 80;
	public double mobDespawnMargin = 16.0;

	// Fake items
	public boolean fakeItemsEnabled = true;
	public int fakeItemsPerPlayer = 12;
	public List<String> itemTypes = new ArrayList<>(DEFAULT_ITEM_TYPES);
	public int fakeItemStackCountMin = 1;
	public int fakeItemStackCountMax = 16;
	public double fakeItemMinRadius = 2.0;
	public double fakeItemRadius = 16.0;
	public double fakeItemMinHeight = -8.0;
	public double fakeItemMaxHeight = 6.0;
	public boolean fakeItemBury = true;
	public boolean fakeItemRequireEnclosed = true;
	public double fakeItemDespawnMargin = 16.0;
	public int fakeItemSpawnBatchPerTick = 4;
	public int fakeItemLifetimeSeconds = 0;
	public int fakeItemResendTicks = 100;

	// Fake blocks (buried ores for block ESP / Xray)
	public boolean fakeBlocksEnabled = true;
	public int fakeBlocksPerPlayer = 24;
	public List<String> blockTypes = new ArrayList<>(DEFAULT_BLOCK_TYPES);
	public double fakeBlockMinRadius = 3.0;
	public double fakeBlockRadius = 24.0;
	public double fakeBlockMinHeight = -24.0;
	public double fakeBlockMaxHeight = -2.0;
	public boolean fakeBlockRequireSolid = true;
	public boolean fakeBlockRequireEnclosed = true;
	public double fakeBlockDespawnMargin = 16.0;
	public int fakeBlockBatchPerTick = 8;
	public int fakeBlockResendTicks = 100;
	public int fakeBlockLifetimeSeconds = 0;

	// Fake storage block entities
	public boolean fakeStorageEnabled = true;
	public int fakeStoragePerPlayer = 12;
	public List<String> storageTypes = new ArrayList<>(DEFAULT_STORAGE_TYPES);
	public double fakeStorageMinRadius = 3.0;
	public double fakeStorageRadius = 20.0;
	public double fakeStorageMinHeight = -8.0;
	public double fakeStorageMaxHeight = 6.0;
	public boolean fakeStorageRequireSolid = true;
	public boolean fakeStorageRequireEnclosed = true;
	public boolean fakeStorageIncludeItems = true;
	public int fakeStorageItemCountMin = 1;
	public int fakeStorageItemCountMax = 12;
	public List<String> storageLootItems = new ArrayList<>(DEFAULT_STORAGE_LOOT);
	public double fakeStorageDespawnMargin = 16.0;
	public int fakeStorageBatchPerTick = 4;
	public int fakeStorageResendTicks = 100;
	public int fakeStorageLifetimeSeconds = 0;

	// Real block masking (anti-Xray / anti-BlockESP / anti-StorageESP)
	public volatile boolean hideRealOres = true;
	public List<String> hiddenOreTypes = new ArrayList<>(DEFAULT_BLOCK_TYPES);
	public String oreMaskFiller = "auto";
	public volatile boolean hideRealStorage = true;
	public List<String> hiddenStorageTypes = new ArrayList<>(DEFAULT_HIDDEN_STORAGE_TYPES);
	public String storageMaskFiller = "auto";
	public volatile boolean storageMaskBlockStates = true;

	public static AntiEspConfig load() {
		AntiEspConfig config = new AntiEspConfig();
		if (Files.isRegularFile(PATH)) {
			try {
				String json = Files.readString(PATH, StandardCharsets.UTF_8);
				AntiEspConfig loaded = GSON.fromJson(json, AntiEspConfig.class);
				if (loaded != null) {
					config = loaded;
				}
			} catch (Exception e) {
				AntiEsp.LOGGER.warn("Failed to read {}, using defaults", PATH, e);
			}
		}
		config.sanitize();
		config.save();
		return config;
	}

	public void save() {
		try {
			Files.createDirectories(PATH.getParent());
			Files.writeString(PATH, GSON.toJson(this), StandardCharsets.UTF_8);
		} catch (IOException e) {
			AntiEsp.LOGGER.warn("Failed to write {}", PATH, e);
		}
	}

	public void sanitize() {
		decoysPerPlayer = clampInt(decoysPerPlayer, 0, 256);
		radius = clampDouble(radius, 1.0, 64.0);
		minRadius = clampDouble(minRadius, 0.5, radius);
		nearRadius = clampDouble(nearRadius, minRadius, radius);
		farRadius = clampDouble(farRadius, nearRadius, radius);
		nearWeight = clampDouble(nearWeight, 0.0, 100.0);
		midWeight = clampDouble(midWeight, 0.0, 100.0);
		farWeight = clampDouble(farWeight, 0.0, 100.0);
		if (nearWeight + midWeight + farWeight <= 0.0) {
			nearWeight = 0.35;
			midWeight = 0.35;
			farWeight = 0.30;
		}
		minHeight = clampDouble(minHeight, -128.0, 128.0);
		maxHeight = clampDouble(maxHeight, minHeight, 128.0);
		sideBySideChance = clampDouble(sideBySideChance, 0.0, 1.0);
		sideBySideMinCount = clampInt(sideBySideMinCount, 1, 64);
		sideBySideMaxCount = clampInt(sideBySideMaxCount, sideBySideMinCount, 64);
		sideBySideSpacing = clampDouble(sideBySideSpacing, 0.0, 16.0);
		sideBySideSpacingJitter = clampDouble(sideBySideSpacingJitter, 0.0, 16.0);
		sideBySideHeightJitter = clampDouble(sideBySideHeightJitter, 0.0, 32.0);
		sideBySideRadiusJitter = clampDouble(sideBySideRadiusJitter, 0.0, 32.0);
		updateIntervalTicks = clampInt(updateIntervalTicks, 1, 200);
		orbitSpeed = clampDouble(orbitSpeed, 0.0, 3.0);
		orbitSpeedVariance = clampDouble(orbitSpeedVariance, 0.0, 0.95);
		stationaryChance = clampDouble(stationaryChance, 0.0, 1.0);
		stationaryDriftRadius = clampDouble(stationaryDriftRadius, 0.0, 16.0);
		orbitRadiusAmplitude = clampDouble(orbitRadiusAmplitude, 0.0, 32.0);
		orbitRadiusFrequencyMin = clampDouble(orbitRadiusFrequencyMin, 0.0, 10.0);
		orbitRadiusFrequencyMax = clampDouble(orbitRadiusFrequencyMax, orbitRadiusFrequencyMin, 10.0);
		bobAmplitudeMin = clampDouble(bobAmplitudeMin, 0.0, 16.0);
		bobAmplitudeMax = clampDouble(bobAmplitudeMax, bobAmplitudeMin, 16.0);
		bobFrequencyMin = clampDouble(bobFrequencyMin, 0.0, 20.0);
		bobFrequencyMax = clampDouble(bobFrequencyMax, bobFrequencyMin, 20.0);
		pitchJitter = (float) clampDouble(pitchJitter, 0.0, 90.0);
		pitchMin = (float) clampDouble(pitchMin, -90.0, 90.0);
		pitchMax = (float) clampDouble(pitchMax, pitchMin, 90.0);
		playerHealth = (float) clampDouble(playerHealth, 1.0, 1024.0);
		crouchChance = clampDouble(crouchChance, 0.0, 1.0);
		crouchToggleMinTicks = clampInt(crouchToggleMinTicks, 1, 20000);
		crouchToggleMaxTicks = clampInt(crouchToggleMaxTicks, crouchToggleMinTicks, 20000);
		actionIntervalMinTicks = clampInt(actionIntervalMinTicks, 1, 20000);
		actionIntervalMaxTicks = clampInt(actionIntervalMaxTicks, actionIntervalMinTicks, 20000);
		offhandSwingChance = clampDouble(offhandSwingChance, 0.0, 1.0);
		latencyMin = clampInt(latencyMin, 0, 2000);
		latencyMax = clampInt(latencyMax, latencyMin, 2000);
		adventureChance = clampDouble(adventureChance, 0.0, 1.0);
		skinPartsMin = clampInt(skinPartsMin, 0, 127);
		skinPartsMax = clampInt(skinPartsMax, skinPartsMin, 127);
		skinPartsRequiredMask = clampInt(skinPartsRequiredMask, 0, 127);
		nameNumberChance = clampDouble(nameNumberChance, 0.0, 1.0);
		nameMaxLength = clampInt(nameMaxLength, 3, 16);
		namePrefixes = normalizeList(namePrefixes, DEFAULT_PREFIXES, true, false);
		nameSuffixes = normalizeList(nameSuffixes, DEFAULT_SUFFIXES, true, true);
		spawnBatchPerTick = clampInt(spawnBatchPerTick, 1, 128);
		decoyLifetimeSeconds = clampInt(decoyLifetimeSeconds, 0, 86400);

		// Fake mobs
		fakeMobsPerPlayer = clampInt(fakeMobsPerPlayer, 0, 256);
		mobTypes = normalizeList(mobTypes, DEFAULT_MOB_TYPES, false, false);
		if (matchesLegacyDefaults(mobTypes)) {
			mobTypes = new ArrayList<>(DEFAULT_MOB_TYPES);
		}
		mobHealth = (float) clampDouble(mobHealth, 1.0, 1024.0);
		mobMinRadius = clampDouble(mobMinRadius, 0.5, 64.0);
		mobRadius = clampDouble(mobRadius, mobMinRadius, 64.0);
		mobMinHeight = clampDouble(mobMinHeight, -128.0, 128.0);
		mobMaxHeight = clampDouble(mobMaxHeight, mobMinHeight, 128.0);
		mobOrbitSpeed = clampDouble(mobOrbitSpeed, 0.0, 3.0);
		mobOrbitSpeedVariance = clampDouble(mobOrbitSpeedVariance, 0.0, 0.95);
		mobOrbitRadiusAmplitude = clampDouble(mobOrbitRadiusAmplitude, 0.0, 32.0);
		mobBobAmplitude = clampDouble(mobBobAmplitude, 0.0, 16.0);
		mobBobFrequency = clampDouble(mobBobFrequency, 0.0, 20.0);
		mobPitchJitter = (float) clampDouble(mobPitchJitter, 0.0, 90.0);
		mobPitchMin = (float) clampDouble(mobPitchMin, -90.0, 90.0);
		mobPitchMax = (float) clampDouble(mobPitchMax, mobPitchMin, 90.0);
		mobUpdateIntervalTicks = clampInt(mobUpdateIntervalTicks, 1, 200);
		mobSpawnBatchPerTick = clampInt(mobSpawnBatchPerTick, 1, 128);
		mobLifetimeSeconds = clampInt(mobLifetimeSeconds, 0, 86400);
		mobResendTicks = clampInt(mobResendTicks, 0, 20000);
		mobWanderSpeed = clampDouble(mobWanderSpeed, 0.01, 1.0);
		mobWanderRadius = clampDouble(mobWanderRadius, 0.5, 64.0);
		mobPauseChance = clampDouble(mobPauseChance, 0.0, 1.0);
		mobPauseMinTicks = clampInt(mobPauseMinTicks, 0, 12000);
		mobPauseMaxTicks = clampInt(mobPauseMaxTicks, mobPauseMinTicks, 12000);
		mobDespawnMargin = clampDouble(mobDespawnMargin, 0.0, 256.0);

		// Fake items
		fakeItemsPerPlayer = clampInt(fakeItemsPerPlayer, 0, 256);
		itemTypes = normalizeList(itemTypes, DEFAULT_ITEM_TYPES, false, false);
		fakeItemStackCountMin = clampInt(fakeItemStackCountMin, 1, 64);
		fakeItemStackCountMax = clampInt(fakeItemStackCountMax, fakeItemStackCountMin, 64);
		fakeItemMinRadius = clampDouble(fakeItemMinRadius, 0.5, 64.0);
		fakeItemRadius = clampDouble(fakeItemRadius, fakeItemMinRadius, 64.0);
		fakeItemMinHeight = clampDouble(fakeItemMinHeight, -128.0, 128.0);
		fakeItemMaxHeight = clampDouble(fakeItemMaxHeight, fakeItemMinHeight, 128.0);
		fakeItemDespawnMargin = clampDouble(fakeItemDespawnMargin, 0.0, 256.0);
		fakeItemSpawnBatchPerTick = clampInt(fakeItemSpawnBatchPerTick, 1, 128);
		fakeItemLifetimeSeconds = clampInt(fakeItemLifetimeSeconds, 0, 86400);
		fakeItemResendTicks = clampInt(fakeItemResendTicks, 0, 20000);

		// Fake blocks
		fakeBlocksPerPlayer = clampInt(fakeBlocksPerPlayer, 0, 256);
		blockTypes = normalizeList(blockTypes, DEFAULT_BLOCK_TYPES, false, false);
		fakeBlockMinRadius = clampDouble(fakeBlockMinRadius, 0.5, 64.0);
		fakeBlockRadius = clampDouble(fakeBlockRadius, fakeBlockMinRadius, 64.0);
		fakeBlockMinHeight = clampDouble(fakeBlockMinHeight, -128.0, 128.0);
		fakeBlockMaxHeight = clampDouble(fakeBlockMaxHeight, fakeBlockMinHeight, 128.0);
		fakeBlockDespawnMargin = clampDouble(fakeBlockDespawnMargin, 0.0, 256.0);
		fakeBlockBatchPerTick = clampInt(fakeBlockBatchPerTick, 1, 128);
		fakeBlockResendTicks = clampInt(fakeBlockResendTicks, 0, 20000);
		fakeBlockLifetimeSeconds = clampInt(fakeBlockLifetimeSeconds, 0, 86400);

		// Fake storage
		fakeStoragePerPlayer = clampInt(fakeStoragePerPlayer, 0, 256);
		storageTypes = normalizeList(storageTypes, DEFAULT_STORAGE_TYPES, false, false);
		fakeStorageMinRadius = clampDouble(fakeStorageMinRadius, 0.5, 64.0);
		fakeStorageRadius = clampDouble(fakeStorageRadius, fakeStorageMinRadius, 64.0);
		fakeStorageMinHeight = clampDouble(fakeStorageMinHeight, -128.0, 128.0);
		fakeStorageMaxHeight = clampDouble(fakeStorageMaxHeight, fakeStorageMinHeight, 128.0);
		fakeStorageItemCountMin = clampInt(fakeStorageItemCountMin, 0, 27);
		fakeStorageItemCountMax = clampInt(fakeStorageItemCountMax, fakeStorageItemCountMin, 27);
		storageLootItems = normalizeList(storageLootItems, DEFAULT_STORAGE_LOOT, false, false);
		fakeStorageDespawnMargin = clampDouble(fakeStorageDespawnMargin, 0.0, 256.0);
		fakeStorageBatchPerTick = clampInt(fakeStorageBatchPerTick, 1, 128);
		fakeStorageResendTicks = clampInt(fakeStorageResendTicks, 0, 20000);
		fakeStorageLifetimeSeconds = clampInt(fakeStorageLifetimeSeconds, 0, 86400);

		// Real block masking
		hiddenOreTypes = normalizeList(hiddenOreTypes, DEFAULT_BLOCK_TYPES, false, false);
		oreMaskFiller = normalizeFiller(oreMaskFiller);
		hiddenStorageTypes = normalizeList(hiddenStorageTypes, DEFAULT_HIDDEN_STORAGE_TYPES, false, false);
		storageMaskFiller = normalizeFiller(storageMaskFiller);
	}

	public boolean validateMaskFillers() {
		String ore = validateFiller(normalizeFiller(oreMaskFiller));
		String storage = validateFiller(normalizeFiller(storageMaskFiller));
		if (!ore.equals(oreMaskFiller) || !storage.equals(storageMaskFiller)) {
			oreMaskFiller = ore;
			storageMaskFiller = storage;
			return true;
		}
		return false;
	}

	private static String normalizeFiller(String raw) {
		if (raw == null) {
			return "auto";
		}
		String value = raw.trim().toLowerCase(Locale.ROOT);
		if (value.isEmpty() || value.equals("auto")) {
			return "auto";
		}
		return value;
	}

	private static String validateFiller(String value) {
		if ("auto".equals(value)) {
			return "auto";
		}
		try {
			Identifier id = Identifier.tryParse(value.contains(":") ? value : "minecraft:" + value);
			if (id == null) {
				return "auto";
			}
			Block block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
			if (block == null || block.defaultBlockState().isAir()) {
				return "auto";
			}
			return value;
		} catch (Throwable t) {
			// Registry may not be available yet during early mod initialization.
			return value;
		}
	}

	private static int clampInt(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}

	private static double clampDouble(double value, double min, double max) {
		if (!Double.isFinite(value)) {
			return min;
		}
		return Math.max(min, Math.min(max, value));
	}

	private static boolean matchesLegacyDefaults(List<String> list) {
		if (list == null || list.size() != LEGACY_DEFAULT_MOB_TYPES.size()) {
			return false;
		}
		for (int i = 0; i < list.size(); i++) {
			if (!LEGACY_DEFAULT_MOB_TYPES.get(i).equalsIgnoreCase(list.get(i))) {
				return false;
			}
		}
		return true;
	}

	private static List<String> normalizeList(List<String> list, List<String> defaults, boolean fallbackWhenEmpty, boolean keepEmpty) {
		if (list == null) {
			return new ArrayList<>(defaults);
		}
		List<String> out = new ArrayList<>();
		for (String raw : list) {
			if (raw == null) {
				continue;
			}
			String value = raw.trim();
			if (value.isEmpty()) {
				if (keepEmpty) {
					out.add("");
				}
				continue;
			}
			out.add(value);
		}
		if (out.isEmpty() && fallbackWhenEmpty) {
			return new ArrayList<>(defaults);
		}
		return out;
	}
}

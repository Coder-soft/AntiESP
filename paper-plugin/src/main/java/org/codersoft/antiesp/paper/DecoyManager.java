package org.codersoft.antiesp.paper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

public final class DecoyManager {
	private static final Map<UUID, ViewerState> STATES = new HashMap<>();
	private static final Set<String> ACTIVE_NAMES = new HashSet<>();
	private static final Set<String> ONLINE_NAMES = new HashSet<>();
	private static final AtomicInteger NEXT_ENTITY_ID = new AtomicInteger(1_000_000_000);
	private static final AtomicInteger ENTITY_COUNTER = resolveEntityCounter();
	private static final Random RANDOM = new Random();

	private static final class ViewerState {
		final UUID viewer;
		ServerLevel level;
		final List<Decoy> players = new ArrayList<>();
		final List<FakeMob> mobs = new ArrayList<>();
		final List<FakeItem> items = new ArrayList<>();
		final List<FakeBlock> blocks = new ArrayList<>();
		final List<FakeBlock> storage = new ArrayList<>();
		final Set<BlockPos> usedBlocks = new HashSet<>();

		ViewerState(UUID viewer) {
			this.viewer = viewer;
		}

		int totalCount() {
			return players.size() + mobs.size() + items.size() + blocks.size() + storage.size();
		}
	}

	private DecoyManager() {
	}

	private static ServerPlayer handle(Player player) {
		return ((CraftPlayer) player).getHandle();
	}

	public static void tick() {
		AntiEspConfig config = AntiEspPlugin.config();
		List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
		Set<UUID> onlineIds = new HashSet<>();
		ONLINE_NAMES.clear();
		for (Player player : online) {
			onlineIds.add(player.getUniqueId());
			ONLINE_NAMES.add(player.getName().toLowerCase(Locale.ROOT));
		}

		for (Player player : online) {
			tickPlayer(handle(player), config);
		}

		Iterator<Map.Entry<UUID, ViewerState>> it = STATES.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, ViewerState> entry = it.next();
			if (!onlineIds.contains(entry.getKey())) {
				releaseNames(entry.getValue());
				it.remove();
			}
		}
	}

	private static void tickPlayer(ServerPlayer player, AntiEspConfig config) {
		ServerLevel level = player.level();
		if (level == null) {
			return;
		}
		PacketMaskHandler.ensureAttached(player);

		ViewerState state = STATES.get(player.getUUID());
		if (state == null) {
			state = new ViewerState(player.getUUID());
			STATES.put(player.getUUID(), state);
		}

		if (state.level != level) {
			// First tick or client-side world changed (dimension switch): remove any
			// old entity/player-info entries and restore blocks, then respawn in the new level.
			clearWithPackets(player, state);
			state.level = level;
		}

		if (!config.enabled) {
			clearWithPackets(player, state);
			return;
		}

		double playerVerticalLimit = Math.max(16.0, maxAbs(config.minHeight, config.maxHeight));
		Iterator<Decoy> pit = state.players.iterator();
		while (pit.hasNext()) {
			Decoy decoy = pit.next();
			if (decoy.isExpired() || outOfRange(decoy.position(player), player, config.radius,
					config.playerDespawnMargin, playerVerticalLimit)) {
				decoy.remove(player);
				ACTIVE_NAMES.remove(decoy.name.toLowerCase(Locale.ROOT));
				pit.remove();
			} else {
				decoy.tick(player, level, config, RANDOM);
			}
		}

		double mobVerticalLimit = Math.max(16.0, maxAbs(config.mobMinHeight, config.mobMaxHeight));
		Iterator<FakeMob> mit = state.mobs.iterator();
		while (mit.hasNext()) {
			FakeMob mob = mit.next();
			if (mob.isExpired() || outOfRange(mob.position(player), player, config.mobRadius,
					config.mobDespawnMargin, mobVerticalLimit)) {
				mob.remove(player);
				mit.remove();
			} else {
				mob.tick(player, level, config, RANDOM);
			}
		}

		double itemVerticalLimit = maxAbs(config.fakeItemMinHeight, config.fakeItemMaxHeight);
		Iterator<FakeItem> iit = state.items.iterator();
		while (iit.hasNext()) {
			FakeItem item = iit.next();
			if (item.isExpired() || outOfRange(item.pos, player, config.fakeItemRadius,
					config.fakeItemDespawnMargin, itemVerticalLimit)) {
				item.remove(player);
				iit.remove();
			} else {
				item.tick(player, config);
			}
		}

		tickBlocks(player, state, state.blocks, config.fakeBlockRadius, config.fakeBlockDespawnMargin,
				maxAbs(config.fakeBlockMinHeight, config.fakeBlockMaxHeight));
		tickBlocks(player, state, state.storage, config.fakeStorageRadius, config.fakeStorageDespawnMargin,
				maxAbs(config.fakeStorageMinHeight, config.fakeStorageMaxHeight));

		spawnPlayers(player, level, state, config);
		spawnMobs(player, level, state, config);
		spawnItems(player, level, state, config);
		spawnBlocks(player, level, state, config);
		spawnStorage(player, level, state, config);
	}

	private static void spawnPlayers(ServerPlayer player, ServerLevel level, ViewerState state, AntiEspConfig config) {
		int target = config.playersEnabled ? config.decoysPerPlayer : 0;
		if (target <= 0) {
			if (!state.players.isEmpty()) {
				for (Decoy decoy : state.players) {
					decoy.remove(player);
				}
				releaseNames(state);
				state.players.clear();
			}
			return;
		}
		int budget = Math.min(config.spawnBatchPerTick, Math.max(0, target - state.players.size()));
		while (budget > 0) {
			int groupSize = 1;
			if (config.sideBySideMaxCount > 1 && RANDOM.nextDouble() < config.sideBySideChance) {
				int minCount = Math.max(1, config.sideBySideMinCount);
				int maxCount = Math.max(minCount, config.sideBySideMaxCount);
				groupSize = DecoyUtil.randomRangeInt(RANDOM, minCount, maxCount);
				groupSize = Math.min(groupSize, budget);
			}
			Decoy.OrbitSpec orbit = Decoy.createOrbit(RANDOM, config);
			for (int i = 0; i < groupSize; i++) {
				double tangent = 0.0;
				double heightOff = 0.0;
				double radialOff = 0.0;
				if (groupSize > 1) {
					double base = (i - (groupSize - 1) / 2.0) * config.sideBySideSpacing;
					tangent = base + jitter(config.sideBySideSpacingJitter);
					heightOff = jitter(config.sideBySideHeightJitter);
					radialOff = jitter(config.sideBySideRadiusJitter);
				}
				Decoy decoy = new Decoy(player, level, nextEntityId(), RANDOM, config, orbit,
						tangent, heightOff, radialOff);
				state.players.add(decoy);
				ACTIVE_NAMES.add(decoy.name.toLowerCase(Locale.ROOT));
				budget--;
			}
		}
	}

	private static void spawnMobs(ServerPlayer player, ServerLevel level, ViewerState state, AntiEspConfig config) {
		int target = config.fakeMobsEnabled ? config.fakeMobsPerPlayer : 0;
		if (target <= 0) {
			if (!state.mobs.isEmpty()) {
				for (FakeMob mob : state.mobs) {
					mob.remove(player);
				}
				state.mobs.clear();
			}
			return;
		}
		int toSpawn = Math.min(config.mobSpawnBatchPerTick, Math.max(0, target - state.mobs.size()));
		for (int i = 0; i < toSpawn; i++) {
			EntityType<?> type = DecoyUtil.randomMobType(config, RANDOM, level);
			if (type == null) {
				break;
			}
			state.mobs.add(new FakeMob(player, level, nextEntityId(), type, RANDOM, config));
		}
	}

	private static void spawnItems(ServerPlayer player, ServerLevel level, ViewerState state, AntiEspConfig config) {
		int target = config.fakeItemsEnabled ? config.fakeItemsPerPlayer : 0;
		if (target <= 0) {
			if (!state.items.isEmpty()) {
				for (FakeItem item : state.items) {
					item.remove(player);
				}
				state.items.clear();
			}
			return;
		}
		if (DecoyUtil.itemEntityType() == null) {
			return;
		}
		int budget = Math.min(config.fakeItemSpawnBatchPerTick, Math.max(0, target - state.items.size()));
		int attempts = 0;
		int maxAttempts = Math.max(1, budget * 16);
		while (budget > 0 && attempts < maxAttempts) {
			attempts++;
			ItemStack stack = DecoyUtil.randomItemStack(config, RANDOM);
			if (stack.isEmpty()) {
				break;
			}
			Vec3 pos = findItemPosition(player, level, config);
			if (pos == null) {
				continue;
			}
			state.items.add(new FakeItem(player, nextEntityId(), RANDOM, stack, pos, config));
			budget--;
		}
	}

	private static void spawnBlocks(ServerPlayer player, ServerLevel level, ViewerState state, AntiEspConfig config) {
		int target = config.fakeBlocksEnabled ? config.fakeBlocksPerPlayer : 0;
		if (target <= 0) {
			if (!state.blocks.isEmpty()) {
				for (FakeBlock block : state.blocks) {
					block.restore(player);
					state.usedBlocks.remove(block.pos);
				}
				state.blocks.clear();
			}
			return;
		}
		int budget = Math.min(config.fakeBlockBatchPerTick, Math.max(0, target - state.blocks.size()));
		int attempts = 0;
		int maxAttempts = Math.max(1, budget * 24);
		while (budget > 0 && attempts < maxAttempts) {
			attempts++;
			BlockState fakeState = DecoyUtil.randomBlockState(config, RANDOM);
			if (fakeState == null) {
				break;
			}
			BlockPos pos = findBuriedBlockPos(player, level,
					config.fakeBlockMinRadius, config.fakeBlockRadius,
					config.fakeBlockMinHeight, config.fakeBlockMaxHeight,
					config.fakeBlockRequireSolid, config.fakeBlockRequireEnclosed, state.usedBlocks);
			if (pos == null) {
				continue;
			}
			BlockState original = level.getBlockState(pos);
			if (original.getBlock() == fakeState.getBlock()) {
				continue;
			}
			FakeBlock block = new FakeBlock(pos, original, fakeState, null, null,
					config.fakeBlockResendTicks, config.fakeBlockLifetimeSeconds, RANDOM);
			block.sendSpawn(player);
			state.blocks.add(block);
			state.usedBlocks.add(pos);
			budget--;
		}
	}

	private static void spawnStorage(ServerPlayer player, ServerLevel level, ViewerState state, AntiEspConfig config) {
		int target = config.fakeStorageEnabled ? config.fakeStoragePerPlayer : 0;
		if (target <= 0) {
			if (!state.storage.isEmpty()) {
				for (FakeBlock block : state.storage) {
					block.restore(player);
					state.usedBlocks.remove(block.pos);
				}
				state.storage.clear();
			}
			return;
		}
		int budget = Math.min(config.fakeStorageBatchPerTick, Math.max(0, target - state.storage.size()));
		int attempts = 0;
		int maxAttempts = Math.max(1, budget * 24);
		while (budget > 0 && attempts < maxAttempts) {
			attempts++;
			DecoyUtil.StorageSpec spec = DecoyUtil.randomStorageSpec(config, RANDOM);
			if (spec == null) {
				break;
			}
			BlockPos pos = findBuriedBlockPos(player, level,
					config.fakeStorageMinRadius, config.fakeStorageRadius,
					config.fakeStorageMinHeight, config.fakeStorageMaxHeight,
					config.fakeStorageRequireSolid, config.fakeStorageRequireEnclosed, state.usedBlocks);
			if (pos == null) {
				continue;
			}
			BlockState original = level.getBlockState(pos);
			if (original.getBlock() == spec.state.getBlock()) {
				continue;
			}
			CompoundTag tag = DecoyUtil.storageTag(pos, spec.type, config, RANDOM);
			FakeBlock block = new FakeBlock(pos, original, spec.state, spec.type, tag,
					config.fakeStorageResendTicks, config.fakeStorageLifetimeSeconds, RANDOM);
			block.sendSpawn(player);
			state.storage.add(block);
			state.usedBlocks.add(pos);
			budget--;
		}
	}

	private static void tickBlocks(ServerPlayer player, ViewerState state, List<FakeBlock> list,
			double maxRadius, double margin, double verticalLimit) {
		Iterator<FakeBlock> it = list.iterator();
		while (it.hasNext()) {
			FakeBlock block = it.next();
			Vec3 center = new Vec3(block.pos.getX() + 0.5, block.pos.getY() + 0.5, block.pos.getZ() + 0.5);
			if (block.isExpired() || outOfRange(center, player, maxRadius, margin, verticalLimit)) {
				block.restore(player);
				state.usedBlocks.remove(block.pos);
				it.remove();
			} else {
				block.tick(player);
			}
		}
	}

	private static Vec3 findItemPosition(ServerPlayer viewer, ServerLevel level, AntiEspConfig config) {
		if (config.fakeItemBury) {
			BlockPos pos = findBuriedBlockPos(viewer, level,
					config.fakeItemMinRadius, config.fakeItemRadius,
					config.fakeItemMinHeight, config.fakeItemMaxHeight,
					true, config.fakeItemRequireEnclosed, null);
			if (pos == null) {
				return null;
			}
			return new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
		}
		double angle = RANDOM.nextDouble() * Math.PI * 2.0;
		double r = DecoyUtil.randomRange(RANDOM, config.fakeItemMinRadius, config.fakeItemRadius);
		double y = viewer.getY() + DecoyUtil.randomRange(RANDOM, config.fakeItemMinHeight, config.fakeItemMaxHeight);
		return new Vec3(viewer.getX() + Math.cos(angle) * r, y, viewer.getZ() + Math.sin(angle) * r);
	}

	private static BlockPos findBuriedBlockPos(ServerPlayer viewer, ServerLevel level,
			double minRadius, double maxRadius, double minHeight, double maxHeight,
			boolean requireSolid, boolean requireEnclosed, Set<BlockPos> used) {
		int minY = level.getMinY();
		int maxY = level.getMaxY();
		for (int attempt = 0; attempt < 64; attempt++) {
			double angle = RANDOM.nextDouble() * Math.PI * 2.0;
			double r = DecoyUtil.randomRange(RANDOM, minRadius, maxRadius);
			double x = viewer.getX() + Math.cos(angle) * r;
			double z = viewer.getZ() + Math.sin(angle) * r;
			double y = viewer.getY() + DecoyUtil.randomRange(RANDOM, minHeight, maxHeight);
			int bx = Mth.floor(x);
			int by = Mth.floor(y);
			int bz = Mth.floor(z);
			if (by < minY || by > maxY) {
				continue;
			}
			BlockPos pos = new BlockPos(bx, by, bz);
			if (used != null && used.contains(pos)) {
				continue;
			}
			if (!level.isLoaded(pos)) {
				continue;
			}
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || state.hasBlockEntity() || BlockMasker.isHiddenBlock(state)) {
				continue;
			}
			if (requireSolid && !state.isSolidRender()) {
				continue;
			}
			if (requireEnclosed) {
				boolean enclosed = true;
				for (Direction dir : Direction.values()) {
					BlockPos neighborPos = pos.relative(dir);
					if (!level.isLoaded(neighborPos)) {
						enclosed = false;
						break;
					}
					BlockState neighbor = level.getBlockState(neighborPos);
					if (neighbor.isAir() || !neighbor.isSolidRender() || neighbor.hasBlockEntity()) {
						enclosed = false;
						break;
					}
				}
				if (!enclosed) {
					continue;
				}
			}
			return pos;
		}
		return null;
	}

	private static boolean outOfRange(Vec3 pos, ServerPlayer viewer, double maxRadius, double margin, double verticalLimit) {
		double dx = pos.x - viewer.getX();
		double dz = pos.z - viewer.getZ();
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		double dy = Math.abs(pos.y - viewer.getY());
		return horizontal > maxRadius + margin || dy > verticalLimit + margin;
	}

	private static double maxAbs(double a, double b) {
		return Math.max(Math.abs(a), Math.abs(b));
	}

	private static double jitter(double amount) {
		if (amount <= 0.0) {
			return 0.0;
		}
		return (RANDOM.nextDouble() * 2.0 - 1.0) * amount;
	}

	private static AtomicInteger resolveEntityCounter() {
		// 1.21.11/26.1.x: Entity.ENTITY_COUNTER. 26.2+: ServerLevel.ENTITY_COUNTER.
		try {
			Field field = Entity.class.getDeclaredField("ENTITY_COUNTER");
			field.setAccessible(true);
			Object value = field.get(null);
			if (value instanceof AtomicInteger counter) {
				return counter;
			}
		} catch (Throwable ignored) {
		}
		try {
			Field field = ServerLevel.class.getDeclaredField("ENTITY_COUNTER");
			field.setAccessible(true);
			Object value = field.get(null);
			if (value instanceof AtomicInteger counter) {
				return counter;
			}
		} catch (Throwable ignored) {
		}
		return null;
	}

	private static int nextEntityId() {
		AtomicInteger counter = ENTITY_COUNTER;
		if (counter != null) {
			for (int attempt = 0; attempt < 8; attempt++) {
				int id = counter.incrementAndGet();
				if (id > 0) {
					// Real entity churn leaves occasional gaps; mirror that so decoy ids
					// do not look like a perfectly contiguous synthetic range.
					if (RANDOM.nextDouble() < 0.12) {
						counter.incrementAndGet();
					}
					return id;
				}
			}
		}
		int id = NEXT_ENTITY_ID.getAndIncrement();
		if (id >= 2_000_000_000) {
			NEXT_ENTITY_ID.set(1_000_000_000);
			return 1_000_000_000;
		}
		return id;
	}

	static String nextName(Random random, AntiEspConfig config) {
		List<String> prefixes = config.namePrefixes;
		List<String> suffixes = config.nameSuffixes;
		if (prefixes == null || prefixes.isEmpty()) {
			prefixes = List.of("Player");
		}
		if (suffixes == null || suffixes.isEmpty()) {
			suffixes = List.of("");
		}
		for (int attempt = 0; attempt < 1000; attempt++) {
			String prefix = prefixes.get(random.nextInt(prefixes.size()));
			String suffix = suffixes.get(random.nextInt(suffixes.size()));
			StringBuilder name = new StringBuilder(prefix).append(suffix);
			if (random.nextDouble() < config.nameNumberChance) {
				name.append(random.nextInt(100));
			}
			if (name.length() > config.nameMaxLength) {
				name.setLength(config.nameMaxLength);
			}
			if (name.length() < 3) {
				continue;
			}
			String key = name.toString().toLowerCase(Locale.ROOT);
			if (!ACTIVE_NAMES.contains(key) && !ONLINE_NAMES.contains(key)) {
				return name.toString();
			}
		}
		return "Player" + (1000 + random.nextInt(8999));
	}

	private static void releaseNames(ViewerState state) {
		for (Decoy decoy : state.players) {
			ACTIVE_NAMES.remove(decoy.name.toLowerCase(Locale.ROOT));
		}
	}

	private static void clearWithPackets(ServerPlayer player, ViewerState state) {
		for (Decoy decoy : state.players) {
			decoy.remove(player);
		}
		for (FakeMob mob : state.mobs) {
			mob.remove(player);
		}
		for (FakeItem item : state.items) {
			item.remove(player);
		}
		for (FakeBlock block : state.blocks) {
			block.restore(player);
		}
		for (FakeBlock block : state.storage) {
			block.restore(player);
		}
		releaseNames(state);
		state.players.clear();
		state.mobs.clear();
		state.items.clear();
		state.blocks.clear();
		state.storage.clear();
		state.usedBlocks.clear();
	}

	static boolean isDecoyBlock(ServerPlayer player, BlockPos pos) {
		if (player == null || pos == null) {
			return false;
		}
		ViewerState state = STATES.get(player.getUUID());
		return state != null && state.usedBlocks.contains(pos);
	}

	public static void onDisconnect(Player player) {
		if (player == null) {
			return;
		}
		ViewerState state = STATES.remove(player.getUniqueId());
		if (state != null) {
			releaseNames(state);
		}
	}

	public static void onServerStopping() {
		STATES.clear();
		ACTIVE_NAMES.clear();
		ONLINE_NAMES.clear();
	}

	public static int clearPlayer(Player player) {
		ViewerState state = STATES.remove(player.getUniqueId());
		if (state == null) {
			return 0;
		}
		int count = state.totalCount();
		clearWithPackets(handle(player), state);
		return count;
	}

	public static int clearAll() {
		int count = 0;
		for (Player player : new ArrayList<>(Bukkit.getOnlinePlayers())) {
			count += clearPlayer(player);
		}
		STATES.clear();
		ACTIVE_NAMES.clear();
		return count;
	}

	public static void respawnAll() {
		for (Player player : new ArrayList<>(Bukkit.getOnlinePlayers())) {
			ViewerState state = STATES.get(player.getUniqueId());
			if (state != null) {
				clearWithPackets(handle(player), state);
			}
		}
	}

	public static int activeCount() {
		int count = 0;
		for (ViewerState state : STATES.values()) {
			count += state.totalCount();
		}
		return count;
	}

	public static int activePlayers() {
		int count = 0;
		for (ViewerState state : STATES.values()) {
			count += state.players.size();
		}
		return count;
	}

	public static int activeMobs() {
		int count = 0;
		for (ViewerState state : STATES.values()) {
			count += state.mobs.size();
		}
		return count;
	}

	public static int activeItems() {
		int count = 0;
		for (ViewerState state : STATES.values()) {
			count += state.items.size();
		}
		return count;
	}

	public static int activeBlocks() {
		int count = 0;
		for (ViewerState state : STATES.values()) {
			count += state.blocks.size();
		}
		return count;
	}

	public static int activeStorage() {
		int count = 0;
		for (ViewerState state : STATES.values()) {
			count += state.storage.size();
		}
		return count;
	}

	public static int countFor(Player player) {
		ViewerState state = STATES.get(player.getUniqueId());
		return state == null ? 0 : state.totalCount();
	}
}

package org.codersoft.antiesp;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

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
	private static final Map<UUID, PlayerDecoys> STATES = new HashMap<>();
	private static final Set<String> ACTIVE_NAMES = new HashSet<>();
	private static final Set<String> ONLINE_NAMES = new HashSet<>();
	private static final AtomicInteger NEXT_ENTITY_ID = new AtomicInteger(1_000_000_000);
	private static final Random RANDOM = new Random();

	private static final String[] PREFIXES = {
			"Alex", "Aiden", "Ari", "Ash", "Ben", "Blake", "Cal", "Cam", "Casey", "Chris",
			"Cody", "Dan", "Dev", "Drew", "Eli", "Ember", "Evan", "Finn", "Gray", "Haru",
			"Hayden", "Ian", "Ivy", "Jace", "Jade", "Jake", "Jay", "Jesse", "Kai", "Kane",
			"Kira", "Leo", "Liam", "Luca", "Mason", "Max", "Mia", "Milo", "Nate", "Nico",
			"Noah", "Nora", "Oli", "Owen", "Quinn", "Reese", "Remy", "Robin", "Ryan", "Sam",
			"Sage", "Sky", "Sora", "Theo", "Toby", "Tyler", "Vale", "Vik", "Will", "Zane"
	};
	private static final String[] SUFFIXES = {
			"", "_", "x", "XD", "_YT", "_MC", "Plays", "Gaming", "Craft", "PvP", "Boi", "Kid",
			"Man", "Wolf", "Fox", "Cat", "Bee", "Oak", "Stone", "Moon", "Star", "Rain", "Fire",
			"Frost", "Storm", "Byte", "Clutch", "Sniper", "Vibe", "Zen", "404", "77", "21", "99"
	};

	private static final class PlayerDecoys {
		final UUID viewer;
		ServerLevel level;
		final List<Decoy> decoys = new ArrayList<>();

		PlayerDecoys(UUID viewer) {
			this.viewer = viewer;
		}
	}

	private DecoyManager() {
	}

	public static void tick(MinecraftServer server) {
		AntiEspConfig config = AntiEsp.config();
		List<ServerPlayer> online = new ArrayList<>(server.getPlayerList().getPlayers());
		ONLINE_NAMES.clear();
		for (ServerPlayer player : online) {
			ONLINE_NAMES.add(player.getGameProfile().name().toLowerCase(Locale.ROOT));
		}

		for (ServerPlayer player : online) {
			tickPlayer(player, config);
		}

		// Drop state for players that are no longer online.
		Iterator<Map.Entry<UUID, PlayerDecoys>> it = STATES.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, PlayerDecoys> entry = it.next();
			if (server.getPlayerList().getPlayer(entry.getKey()) == null) {
				releaseNames(entry.getValue());
				it.remove();
			}
		}
	}

	private static void tickPlayer(ServerPlayer player, AntiEspConfig config) {
		if (!(player.level() instanceof ServerLevel level)) {
			return;
		}

		PlayerDecoys state = STATES.get(player.getUUID());
		if (state == null) {
			state = new PlayerDecoys(player.getUUID());
			STATES.put(player.getUUID(), state);
		}

		if (state.level != level) {
			// First tick or client-side world changed (dimension switch): remove any
			// old entity/player-info entries, then respawn in the new level.
			clearWithPackets(player, state);
			state.level = level;
		}

		if (!config.enabled) {
			clearWithPackets(player, state);
			return;
		}

		// Expire / churn decoys if configured.
		if (!state.decoys.isEmpty() && config.decoyLifetimeSeconds > 0) {
			Iterator<Decoy> it = state.decoys.iterator();
			while (it.hasNext()) {
				Decoy decoy = it.next();
				if (decoy.isExpired()) {
					decoy.remove(player);
					ACTIVE_NAMES.remove(decoy.name.toLowerCase(Locale.ROOT));
					it.remove();
				}
			}
		}

		int target = config.decoysPerPlayer;
		int toSpawn = Math.min(config.spawnBatchPerTick, Math.max(0, target - state.decoys.size()));
		for (int i = 0; i < toSpawn; i++) {
			Decoy decoy = new Decoy(player, level, nextEntityId(), RANDOM, config);
			state.decoys.add(decoy);
			ACTIVE_NAMES.add(decoy.name.toLowerCase(Locale.ROOT));
		}

		for (Decoy decoy : state.decoys) {
			decoy.tick(player, level, config, RANDOM);
		}
	}

	private static int nextEntityId() {
		int id = NEXT_ENTITY_ID.getAndIncrement();
		if (id >= 2_000_000_000) {
			NEXT_ENTITY_ID.set(1_000_000_000);
			return 1_000_000_000;
		}
		return id;
	}

	static String nextName(Random random) {
		for (int attempt = 0; attempt < 1000; attempt++) {
			String prefix = PREFIXES[random.nextInt(PREFIXES.length)];
			String suffix = SUFFIXES[random.nextInt(SUFFIXES.length)];
			StringBuilder name = new StringBuilder(prefix).append(suffix);
			if (random.nextInt(4) == 0) {
				name.append(random.nextInt(100));
			}
			if (name.length() > 16) {
				name.setLength(16);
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

	private static void releaseNames(PlayerDecoys state) {
		for (Decoy decoy : state.decoys) {
			ACTIVE_NAMES.remove(decoy.name.toLowerCase(Locale.ROOT));
		}
	}

	private static void clearWithPackets(ServerPlayer player, PlayerDecoys state) {
		for (Decoy decoy : state.decoys) {
			decoy.remove(player);
		}
		releaseNames(state);
		state.decoys.clear();
	}

	public static void onDisconnect(ServerPlayer player) {
		PlayerDecoys state = STATES.remove(player.getUUID());
		if (state != null) {
			releaseNames(state);
		}
	}

	public static void onServerStopping(MinecraftServer server) {
		STATES.clear();
		ACTIVE_NAMES.clear();
		ONLINE_NAMES.clear();
	}

	public static int clearPlayer(ServerPlayer player) {
		PlayerDecoys state = STATES.remove(player.getUUID());
		if (state == null) {
			return 0;
		}
		int count = state.decoys.size();
		clearWithPackets(player, state);
		return count;
	}

	public static int clearAll(MinecraftServer server) {
		int count = 0;
		for (ServerPlayer player : new ArrayList<>(server.getPlayerList().getPlayers())) {
			count += clearPlayer(player);
		}
		STATES.clear();
		ACTIVE_NAMES.clear();
		return count;
	}

	public static void respawnAll(MinecraftServer server) {
		for (ServerPlayer player : new ArrayList<>(server.getPlayerList().getPlayers())) {
			PlayerDecoys state = STATES.get(player.getUUID());
			if (state != null) {
				clearWithPackets(player, state);
			}
		}
	}

	public static int activeCount() {
		int count = 0;
		for (PlayerDecoys state : STATES.values()) {
			count += state.decoys.size();
		}
		return count;
	}

	public static int countFor(ServerPlayer player) {
		PlayerDecoys state = STATES.get(player.getUUID());
		return state == null ? 0 : state.decoys.size();
	}
}

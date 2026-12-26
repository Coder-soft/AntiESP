package org.codersoft.antiesp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class AntiEspConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("antiesp.json");

	public boolean enabled = true;
	public int decoysPerPlayer = 24;
	public double radius = 12.0;
	public double minRadius = 2.5;
	public double heightSpread = 5.0;
	public boolean invisible = true;
	public boolean listed = false;
	public int updateIntervalTicks = 2;
	public double orbitSpeed = 0.45;
	public int spawnBatchPerTick = 4;
	public int decoyLifetimeSeconds = 0;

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
		decoysPerPlayer = Math.max(0, Math.min(decoysPerPlayer, 128));
		radius = Math.max(1.0, Math.min(radius, 64.0));
		minRadius = Math.max(0.5, Math.min(minRadius, radius));
		heightSpread = Math.max(0.0, Math.min(heightSpread, 32.0));
		updateIntervalTicks = Math.max(1, Math.min(updateIntervalTicks, 20));
		orbitSpeed = Math.max(0.0, Math.min(orbitSpeed, 3.0));
		spawnBatchPerTick = Math.max(1, Math.min(spawnBatchPerTick, 64));
		decoyLifetimeSeconds = Math.max(0, decoyLifetimeSeconds);
	}
}

package fr.pvpfaction.updater;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Local client configuration for the PreLaunch Auto-Updater (config/pvpfaction_updater.json).
 */
public class UpdaterConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	public static final String DEFAULT_VERSION_URL =
		"https://raw.githubusercontent.com/2uLSdk2DSflodcvj/pvpfaction-mod/main/version.json";

	@SerializedName("auto_update")
	public boolean autoUpdate = true;

	@SerializedName("version_url")
	public String versionUrl = DEFAULT_VERSION_URL;

	@SerializedName("timeout_seconds")
	public int timeoutSeconds = 4;

	public int getEffectiveTimeoutSeconds() {
		if (timeoutSeconds <= 0) {
			return 4;
		}
		return Math.min(timeoutSeconds, 15);
	}

	public static UpdaterConfig loadOrCreate(Path configFile) {
		if (Files.exists(configFile)) {
			try (Reader reader = Files.newBufferedReader(configFile, StandardCharsets.UTF_8)) {
				UpdaterConfig loaded = GSON.fromJson(reader, UpdaterConfig.class);
				if (loaded != null) {
					if (loaded.versionUrl == null) {
						loaded.versionUrl = DEFAULT_VERSION_URL;
					}
					return loaded;
				}
			} catch (Exception ignored) {
				// Fallback to default config without blocking game startup
			}
		}

		UpdaterConfig defaults = new UpdaterConfig();
		defaults.save(configFile);
		return defaults;
	}

	public void save(Path configFile) {
		try {
			Path parent = configFile.getParent();
			if (parent != null) {
				Files.createDirectories(parent);
			}
			try (Writer writer = Files.newBufferedWriter(configFile, StandardCharsets.UTF_8)) {
				GSON.toJson(this, writer);
			}
		} catch (IOException ignored) {
		}
	}
}

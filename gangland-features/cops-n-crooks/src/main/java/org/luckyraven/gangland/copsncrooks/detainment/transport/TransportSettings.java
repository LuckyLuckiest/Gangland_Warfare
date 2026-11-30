package org.luckyraven.gangland.copsncrooks.detainment.transport;

import org.bukkit.configuration.ConfigurationSection;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;

import java.io.IOException;

/**
 * {@code Transport} of {@code copsncrooks/transport.yml} (0.22.0 lane transport).
 *
 * @param enabled {@code Transport.Enabled}: off = the shipped 20 s countdown
 * @param escortSize {@code Transport.Escort_Size}: escort cops beside the transport officer (their own cap)
 * @param leashDistance {@code Transport.Leash_Distance}: blocks the prisoner may drift from the officer
 * @param maxDistance {@code Transport.Max_Distance}: farthest station with a jail a transport walks to
 * @param maxSeconds {@code Transport.Max_Seconds}: a transport not arrived by then commits the prisoner at once
 * @param alertEnabled {@code Transport.Alert.Enabled}
 * @param alertIntervalSeconds {@code Transport.Alert.Interval_Seconds}
 * @since 0.22.0
 */
public record TransportSettings(boolean enabled, int escortSize, double leashDistance, double maxDistance,
                                int maxSeconds, boolean alertEnabled, int alertIntervalSeconds) {

	/** The largest {@code Escort_Size} read from the file; a bigger configured value reads as this. */
	public static final int MAX_ESCORT_SIZE = 8;

	public static final TransportSettings DEFAULT = new TransportSettings(true, 2, 4.0, 300.0, 180, true, 10);

	/** The settings read from {@code section}'s {@code Transport} keys; a missing or invalid key reads as its default. */
	public static TransportSettings from(ConfigurationSection section) {
		ConfigurationSection root = section == null ? null : section.getConfigurationSection("Transport");
		if (root == null) {
			return DEFAULT;
		}

		ConfigurationSection alert = root.getConfigurationSection("Alert");
		return new TransportSettings(
				bool(root, "Enabled", DEFAULT.enabled),
				Math.min(MAX_ESCORT_SIZE, integer(root, "Escort_Size", DEFAULT.escortSize, 0)),
				number(root, "Leash_Distance", DEFAULT.leashDistance),
				number(root, "Max_Distance", DEFAULT.maxDistance),
				integer(root, "Max_Seconds", DEFAULT.maxSeconds, 1),
				bool(alert, "Enabled", DEFAULT.alertEnabled),
				integer(alert, "Interval_Seconds", DEFAULT.alertIntervalSeconds, 1)
		);
	}

	/** The settings of the registered {@code transport} file, {@link #DEFAULT} when it is missing. */
	public static TransportSettings load(FileManager fileManager) {
		try {
			fileManager.checkFileLoaded("transport");
			FileHandler handler = fileManager.getFile("transport");
			if (handler == null) {
				return DEFAULT;
			}
			return from(handler.getFileConfiguration());
		} catch (IOException | RuntimeException exception) {
			return DEFAULT;
		}
	}

	private static boolean bool(ConfigurationSection section, String key, boolean fallback) {
		return section == null ? fallback : section.getBoolean(key, fallback);
	}

	private static int integer(ConfigurationSection section, String key, int fallback, int minimum) {
		if (section == null || !section.isInt(key) || section.getInt(key) < minimum) {
			return fallback;
		}
		return section.getInt(key);
	}

	private static double number(ConfigurationSection section, String key, double fallback) {
		if (section == null || !(section.isInt(key) || section.isDouble(key)) || section.getDouble(key) <= 0) {
			return fallback;
		}
		return section.getDouble(key);
	}
}

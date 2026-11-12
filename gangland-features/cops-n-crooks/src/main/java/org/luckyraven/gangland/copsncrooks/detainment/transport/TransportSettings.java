package org.luckyraven.gangland.copsncrooks.detainment.transport;

import org.bukkit.configuration.ConfigurationSection;
import org.luckyraven.keystone.persistence.FileManager;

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

	/** TDD stub: zeros until the chunk that fills in the shipped values. */
	public static final TransportSettings DEFAULT = new TransportSettings(false, 0, 0.0, 0.0, 0, false, 0);

	/** The settings read from {@code section}'s {@code Transport} keys; a missing or invalid key reads as its default. */
	public static TransportSettings from(ConfigurationSection section) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The settings of the registered {@code transport} file, {@link #DEFAULT} when it is missing. */
	public static TransportSettings load(FileManager fileManager) {
		throw new UnsupportedOperationException("TDD stub");
	}
}

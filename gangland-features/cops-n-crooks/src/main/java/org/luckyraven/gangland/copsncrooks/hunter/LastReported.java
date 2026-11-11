package org.luckyraven.gangland.copsncrooks.hunter;

import org.bukkit.Location;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Where each player's crime was last reported (0.22.0, D-22-61): fed by uncancelled {@code CrimeCommittedEvent}s and read
 * by the hunters (the tip of a posse) and, later, the licence lane. Main-thread only.
 *
 * @since 0.22.0
 */
public final class LastReported {

	/** A reported spot and the clock reading it was reported at. */
	public record Entry(Location location, long at) {
	}

	private final LongSupplier clock;

	public LastReported(LongSupplier clock) {
		this.clock = clock;
	}

	/** Stores a copy of {@code where} (the caller's Location may move) stamped with the clock, replacing any earlier one. */
	public void report(UUID playerId, Location where) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The last reported spot of {@code playerId}, or {@code null} when none. */
	@Nullable
	public Entry get(UUID playerId) {
		throw new UnsupportedOperationException("TDD stub");
	}
}

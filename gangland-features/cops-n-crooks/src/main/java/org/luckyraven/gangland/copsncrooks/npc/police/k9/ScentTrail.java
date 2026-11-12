package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import org.bukkit.Location;
import org.jetbrains.annotations.Nullable;

/**
 * One hunted player's scent: a ring buffer of one position per second, at most {@code seconds} of them. Pure, no world
 * calls; the K9 controller's 1 Hz task is its only writer. A clear (water, world change) remembers its time, so a dog
 * that tracks from before the break loses the scent (D-23-24). @since 0.23.0
 */
public final class ScentTrail {

	/** Minimum gap between two kept samples. */
	public static final long SAMPLE_GAP_MS = 1_000L;

	public record Scent(Location at, long time) {

	}

	public ScentTrail(int seconds) {
		// TDD stub: no state yet
	}

	/** Keeps {@code at} when it is at least 1000 ms after the last sample; {@code inWater} or a world change clears. */
	public void sample(Location at, boolean inWater, long now) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The first sample newer than {@code time}; {@code null} at the end and for a {@code time} before the last break. */
	public @Nullable Scent after(long time) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The newest sample, {@code null} when empty. */
	public @Nullable Scent latest() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public int size() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public boolean isEmpty() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public void clear() {
		throw new UnsupportedOperationException("TDD stub");
	}
}

package org.luckyraven.gangland.copsncrooks.wanted.gangheat;

import org.luckyraven.gangland.copsncrooks.wanted.gangheat.TurfOwnerLookup.TurfPlace;

import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Per-turf heat, memory only: crimes add, time cools (lazily on every read and write, so a missed tick loses nothing),
 * the owner gang is warned once per climb past {@code Warn_Share} of {@code Raid_At}.
 *
 * @since 0.22.0
 */
public final class GangHeatMeter {

	public GangHeatMeter(Supplier<GangHeatSettings> settings, LongSupplier clock, Consumer<TurfPlace> warn) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Cools, adds {@code weight x Per_Heat}, warns once at the share, logs and returns the new total. */
	public double add(TurfPlace turf, double weight) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The cooled heat of {@code turfId}, 0 when it has none. */
	public double heatOf(int turfId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Forgets the turf's heat and its warning. */
	public void reset(int turfId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The 60 s tick: cools every turf and drops the ones at zero. */
	public void tick() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Forgets everything. */
	public void clear() {
		throw new UnsupportedOperationException("TDD stub");
	}
}

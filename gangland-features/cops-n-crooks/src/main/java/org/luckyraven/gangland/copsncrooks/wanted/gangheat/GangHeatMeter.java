package org.luckyraven.gangland.copsncrooks.wanted.gangheat;

import lombok.CustomLog;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.TurfOwnerLookup.TurfPlace;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Per-turf heat, memory only: crimes add, time cools (lazily on every read and write, so a missed tick loses nothing),
 * the owner gang is warned once per climb past {@code Warn_Share} of {@code Raid_At}.
 * <p>
 * Main thread only. Cooling is continuous: {@code Cool_Per_Minute} heat leaves each turf per elapsed minute, clamped
 * at zero.
 * <p>
 * ponytail: one HashMap, no locks, no persistence (P-HEAT-6: a restart holds nothing); a shared meter would need a lock.
 *
 * @since 0.22.0
 */
@CustomLog
public final class GangHeatMeter {

	private static final double MILLIS_PER_MINUTE = 60_000.0;

	private final Supplier<GangHeatSettings> settings;
	private final LongSupplier clock;
	private final Consumer<TurfPlace> warn;
	private final Map<Integer, State> states = new HashMap<>();

	public GangHeatMeter(Supplier<GangHeatSettings> settings, LongSupplier clock, Consumer<TurfPlace> warn) {
		this.settings = settings;
		this.clock = clock;
		this.warn = warn;
	}

	/** Cools, adds {@code weight x Per_Heat}, warns once at the share, logs and returns the new total. */
	public double add(TurfPlace turf, double weight) {
		GangHeatSettings current = settings.get();
		State cooled = cooled(states.get(turf.turfId()), current);
		double heat = cooled.heat() + weight * current.perHeat();
		boolean warned = cooled.warned();

		if (!warned && heat >= warnThreshold(current)) {
			warned = true;
			warn.accept(turf);
		}

		states.put(turf.turfId(), new State(heat, cooled.at(), warned));
		log.debug("GANGHEAT {} +{} = {}", turf.name(), weight * current.perHeat(), heat);
		return heat;
	}

	/** The cooled heat of {@code turfId}, 0 when it has none. */
	public double heatOf(int turfId) {
		return cooled(states.get(turfId), settings.get()).heat();
	}

	/** Forgets the turf's heat and its warning. */
	public void reset(int turfId) {
		states.remove(turfId);
	}

	/** The 60 s tick: cools every turf and drops the ones at zero. */
	public void tick() {
		GangHeatSettings current = settings.get();
		states.replaceAll((turfId, state) -> cooled(state, current));
		states.values().removeIf(state -> state.heat() <= 0);
	}

	/** Forgets everything. */
	public void clear() {
		states.clear();
	}

	/** Cools {@code state} to now (a missing state is 0 heat); the warning rearms once the heat drops below the share. */
	private State cooled(State state, GangHeatSettings current) {
		long now = clock.getAsLong();
		if (state == null) {
			return new State(0, now, false);
		}

		double elapsedMinutes = (now - state.at()) / MILLIS_PER_MINUTE;
		double heat = Math.max(0, state.heat() - elapsedMinutes * current.coolPerMinute());
		return new State(heat, now, state.warned() && heat >= warnThreshold(current));
	}

	private static double warnThreshold(GangHeatSettings current) {
		return current.raidAt() * current.warnShare();
	}

	/** One turf's heat as of {@code at}; {@code warned} is true while the turf sits at or above the share. */
	private record State(double heat, long at, boolean warned) {
	}

}

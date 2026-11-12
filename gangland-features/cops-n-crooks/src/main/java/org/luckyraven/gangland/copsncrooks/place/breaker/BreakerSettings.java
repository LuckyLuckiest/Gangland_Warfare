package org.luckyraven.gangland.copsncrooks.place.breaker;

import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.util.function.Supplier;

/**
 * {@code Breakers} block of {@code copsncrooks/breakers.yml} (0.22.0 lane breakers, SPEC-0.22.0 section 13).
 *
 * @param enabled         {@code false} turns every breaker off.
 * @param restoreSeconds  the structure rebuilds after this long.
 * @param stunRadius      cops this close to the structure are stunned.
 * @param slownessLevel   Slowness level given to stunned cops (2 = Slowness II).
 * @param slownessSeconds how long the Slowness lasts.
 * @param damage          damage dealt to stunned cops.
 * @param maxBlocks       most blocks of one structure that fall.
 * @param arrowTrigger    an arrow hitting the trigger fires it.
 * @param bulletTrigger   a Bartizan bullet hitting the trigger fires it.
 * @since 0.22.0
 */
public record BreakerSettings(boolean enabled, int restoreSeconds, double stunRadius, int slownessLevel,
                              int slownessSeconds, double damage, int maxBlocks, boolean arrowTrigger,
                              boolean bulletTrigger) {

	/** The shipped {@code Breakers} block (equal to {@code copsncrooks/breakers.yml}). */
	// TDD stub: neutral zeros; the lane's settings chunk sets the spec values (true, 90, 6.0, 2, 5, 4.0, 400, true, true).
	public static final BreakerSettings DEFAULT = new BreakerSettings(false, 0, 0.0, 0, 0, 0.0, 0, false, false);

	/** Reads the {@code Breakers} block of the file; a null file, a missing block or key is its default. */
	public static BreakerSettings parse(@Nullable NodeReader file) {
		// TDD stub: the lane's settings chunk reads the file.
		return DEFAULT;
	}

	/** Live settings: {@link #get()} reads again every call, so a reloaded file is seen at once. */
	@FunctionalInterface
	public interface Source {

		BreakerSettings get();

		/** A source that parses {@code file} on every call. */
		static Source reading(Supplier<NodeReader> file) {
			return () -> parse(file.get());
		}
	}
}

package org.luckyraven.gangland.copsncrooks.jail;

import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.util.List;

/**
 * {@code Jail} of {@code copsncrooks/jail.yml}: the playable jail (volumes, quarry, commissary, yard).
 *
 * <p>TDD skeleton (cnc22 jail): the shipped values and the reader arrive with the green chunks.
 *
 * @param enabled     master switch of the volume features (quarry, commissary, yard); visuals follow {@code blindInJail}.
 * @param blindInJail {@code true} keeps Blindness and Slowness for the whole sentence (0.21.8 behaviour).
 * @since 0.22.0
 */
public record JailSettings(boolean enabled, boolean blindInJail, Quarry quarry, Commissary commissary, Yard yard) {

	/**
	 * {@code Jail.Quarry}.
	 *
	 * @param secondsPerBlock seconds taken off the sentence per mined block.
	 * @param maxShare        most of the original sentence the quarry can cut (0.5 = half).
	 * @param paceMillis      at most one credit this often.
	 * @param materials       upper-case material names that count; the block stays in place.
	 */
	public record Quarry(boolean enabled, int secondsPerBlock, double maxShare, long paceMillis,
	                     List<String> materials) {
	}

	/** {@code Jail.Commissary}: one {@link Item} per configured snack. */
	public record Commissary(boolean enabled, List<Item> items) {

		/** One commissary entry: {@code id} is the YAML key, {@code material} an XSeries name. */
		public record Item(String id, String material, int amount, double price) {
		}
	}

	/** {@code Jail.Yard}. */
	public record Yard(boolean enabled) {
	}

	/** The shipped {@code Jail} (skeleton: everything off, filled by the settings chunk). */
	public static final JailSettings DEFAULT = new JailSettings(false, false, new Quarry(false, 0, 0, 0, List.of()),
	                                                            new Commissary(false, List.of()), new Yard(false));

	/** Quarry credit is on: the master switch and {@code Quarry.Enabled}. */
	public boolean quarryActive() {
		return false;
	}

	/** The commissary button is on: the master switch and {@code Commissary.Enabled}. */
	public boolean commissaryActive() {
		return false;
	}

	/** The yard exemption is on: the master switch and {@code Yard.Enabled}. */
	public boolean yardActive() {
		return false;
	}

	/** Reads the {@code Jail} section; a null section, or a missing block or key, is its default. */
	public static JailSettings parse(@Nullable NodeReader jail) {
		throw new UnsupportedOperationException("TDD stub");
	}
}

package org.luckyraven.gangland.copsncrooks.record;

import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.util.function.Supplier;

/**
 * {@code Record} of {@code copsncrooks/record.yml}. TDD skeleton: {@link #DEFAULT} is neutral and the readers are stubs.
 *
 * @param enabled                 {@code false} writes nothing and shows an empty sheet.
 * @param bountyPerHeat           a crime's record bounty = its heat x this.
 * @param recognized              district bounty at which a cop there recognizes you; 0 = off.
 * @param deadOrAlive             district bounty at which cops there shoot first; 0 = off.
 * @param coolSharePerDay         share of an open crime's bounty that cools off per full real day, 0 to 1.
 * @param noDistrict              district name for a crime outside every district.
 * @param payoffStationRadius     blocks from a station within which {@code /glw record pay} works.
 * @param payoffMultiplier        pay-off price = district bounty x this.
 * @param recognizeSightRange     blocks a cop recognizes a record holder from.
 * @param recognizeCooldownSeconds seconds before a new recognition.
 * @since 0.22.0
 */
public record RecordSettings(boolean enabled, double bountyPerHeat, int recognized, int deadOrAlive,
                             double coolSharePerDay, String noDistrict, double payoffStationRadius,
                             double payoffMultiplier, double recognizeSightRange, int recognizeCooldownSeconds) {

	/** TDD stub: neutral. The green chunk sets the shipped values (equal to record.yml). */
	public static final RecordSettings DEFAULT = new RecordSettings(false, 0, 0, 0, 0, "", 0, 0, 0, 0);

	/** Reads the {@code Record} block of the file; a null file, a missing block or key is its default. */
	public static RecordSettings parse(@Nullable NodeReader file) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** {@code true} when the record is on and {@code Recognized} is above 0. */
	public boolean recognizedActive() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** {@code true} when the record is on and {@code Dead_Or_Alive} is above 0. */
	public boolean deadOrAliveActive() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Live settings: {@link #get()} reads again every call, so a reloaded file is seen at once. */
	@FunctionalInterface
	public interface Source {

		RecordSettings get();

		/** A source that parses {@code file} on every call. */
		static Source reading(Supplier<NodeReader> file) {
			throw new UnsupportedOperationException("TDD stub");
		}
	}
}

package org.luckyraven.gangland.copsncrooks.record;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Pure formatter of the {@code /glw record} lines. TDD skeleton.
 *
 * @since 0.22.0
 */
public final class RapSheet {

	private RapSheet() {
	}

	/**
	 * Header, one row per district, "Recognized in" / "Dead or Alive in" lines for districts over the thresholds, and
	 * "Pay off at" the nearest station; a single empty line when there is no district.
	 */
	public static List<String> lines(RecordMessages messages, String playerName, List<CriminalRecord.District> districts,
	                                 RecordSettings settings, @Nullable String stationName) {
		throw new UnsupportedOperationException("TDD stub");
	}
}

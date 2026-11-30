package org.luckyraven.gangland.copsncrooks.record;

import org.jetbrains.annotations.Nullable;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Pure formatter of the {@code /glw record} lines.
 *
 * @since 0.22.0
 */
public final class RapSheet {

	private RapSheet() {
	}

	/**
	 * Header, one row per district, "Recognized in" / "Dead or Alive in" lines for districts over the thresholds, and
	 * "Pay off at" the nearest station; a single {@code SHEET_EMPTY} line when there is no district.
	 */
	public static List<String> lines(RecordMessages messages, String playerName, List<CriminalRecord.District> districts,
	                                 RecordSettings settings, @Nullable String stationName) {
		if (districts.isEmpty()) {
			return List.of(messages.format(RecordMessages.Key.SHEET_EMPTY, Map.of("player", playerName)));
		}

		List<String> lines = new ArrayList<>();
		lines.add(messages.format(RecordMessages.Key.SHEET_HEADER, Map.of("player", playerName)));
		for (CriminalRecord.District district : districts) {
			lines.add(messages.format(RecordMessages.Key.SHEET_ROW, Map.of(
					"district", district.name(),
					"crimes", crimes(district.crimes()),
					"heat", grouped(district.heat()),
					"bounty", grouped(district.bounty()))));
		}
		for (CriminalRecord.District district : districts) {
			if (settings.deadOrAliveActive() && district.bounty() >= settings.deadOrAlive()) {
				lines.add(messages.format(RecordMessages.Key.SHEET_DEAD_OR_ALIVE, Map.of(
						"district", district.name(), "bounty", grouped(district.bounty()))));
			} else if (settings.recognizedActive() && district.bounty() >= settings.recognized()) {
				lines.add(messages.format(RecordMessages.Key.SHEET_RECOGNIZED, Map.of("district", district.name())));
			}
		}
		if (stationName != null && districts.stream().anyMatch(district -> district.bounty() > 0)) {
			lines.add(messages.format(RecordMessages.Key.SHEET_PAY_AT, Map.of("station", stationName)));
		}
		return lines;
	}

	/** {@code Id} or {@code Id xN} (N above 1), joined by {@code ", "} in map order. */
	private static String crimes(Map<String, Integer> crimes) {
		return crimes.entrySet().stream()
				.map(entry -> entry.getValue() > 1 ? entry.getKey() + " x" + entry.getValue() : entry.getKey())
				.collect(Collectors.joining(", "));
	}

	/** Thousands grouped with commas whatever the server locale. */
	private static String grouped(long value) {
		return NumberFormat.getIntegerInstance(Locale.US).format(value);
	}

}

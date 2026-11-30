package org.luckyraven.gangland.copsncrooks.record;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link RapSheet} (0.22.0, P-REC-5, page 2976-3026): the formatter only chooses lines and fills their placeholders;
 * the wording is the message YAML. The mocked messages render a line as {@code KEY{placeholder=value, ...}} so the
 * test pins what is sent for each line.
 */
@DisplayName("RapSheet - the lines of /glw record")
class RapSheetTest {

	private RecordMessages messages;
	private Locale         locale;

	@BeforeEach
	void setUp() {
		locale   = Locale.getDefault();
		messages = mock(RecordMessages.class);
		when(messages.format(any(RecordMessages.Key.class), anyMap())).thenAnswer(
				invocation -> invocation.getArgument(0, RecordMessages.Key.class).name() +
				              new TreeMap<>(invocation.<Map<String, String>>getArgument(1)));
	}

	@AfterEach
	void tearDown() {
		Locale.setDefault(locale);
	}

	private static CriminalRecord.District district(String name, int heat, long bounty, Object... crimes) {
		Map<String, Integer> map = new LinkedHashMap<>();
		for (int i = 0; i < crimes.length; i += 2) {
			map.put((String) crimes[i], (Integer) crimes[i + 1]);
		}
		return new CriminalRecord.District(name, map, heat, bounty);
	}

	@Test
	@DisplayName("page layout: header, a Market row 'Kill_Cop x2' heat 300 bounty 3,000, a Docks row, in the given order")
	void matchesPageLayout() {
		List<String> lines = RapSheet.lines(messages, "Steve",
		                                    List.of(district("Market", 300, 3000, "Kill_Cop", 2),
		                                            district("Docks", 200, 2000, "Store_Robbery", 1)),
		                                    RecordFixture.spec(), null);

		// both bounties are over the shipped Recognized line (1000), so each district also gets its Recognized line
		assertEquals(List.of("SHEET_HEADER{player=Steve}",
		                     "SHEET_ROW{bounty=3,000, crimes=Kill_Cop x2, district=Market, heat=300}",
		                     "SHEET_ROW{bounty=2,000, crimes=Store_Robbery, district=Docks, heat=200}",
		                     "SHEET_RECOGNIZED{district=Market}",
		                     "SHEET_RECOGNIZED{district=Docks}"), lines);
	}

	@Test
	@DisplayName("several crimes in one district are joined in order, only a repeated one gets xN")
	void severalCrimesJoined() {
		List<String> lines = RapSheet.lines(messages, "Steve",
		                                    List.of(district("Market", 500, 500, "Kill_Cop", 2, "Store_Robbery", 1)),
		                                    RecordFixture.spec(), null);

		assertEquals("SHEET_ROW{bounty=500, crimes=Kill_Cop x2, Store_Robbery, district=Market, heat=500}", lines.get(1));
	}

	@Test
	@DisplayName("thousands are separated by commas whatever the server locale")
	void groupingIsLocaleIndependent() {
		Locale.setDefault(Locale.GERMANY);

		List<String> lines = RapSheet.lines(messages, "Steve", List.of(district("Market", 123456, 1234567, "Kill_Cop", 1)),
		                                    RecordFixture.spec(), null);

		assertEquals("SHEET_ROW{bounty=1,234,567, crimes=Kill_Cop, district=Market, heat=123,456}", lines.get(1));
	}

	@Test
	@DisplayName("Recognized and Dead_Or_Alive lines follow the configured thresholds, not hard-coded numbers")
	void thresholdsComeFromSettings() {
		RecordSettings custom = RecordFixture.with(true, 10.0, 500, 2000, 0.25, 1.0);

		List<String> lines = RapSheet.lines(messages, "Steve",
		                                    List.of(district("Market", 60, 600, "Car_Theft", 1),
		                                            district("Docks", 250, 2500, "Kill_Cop", 1),
		                                            district("Northside", 40, 400, "Car_Theft", 1)), custom, null);

		assertTrue(lines.contains("SHEET_RECOGNIZED{district=Market}"), lines.toString());
		assertTrue(lines.contains("SHEET_DEAD_OR_ALIVE{bounty=2,500, district=Docks}"), lines.toString());
		assertEquals(1, lines.stream().filter(l -> l.startsWith("SHEET_RECOGNIZED")).count(),
		             "Docks is DoA only, Northside is under 500: " + lines);
		assertEquals(1, lines.stream().filter(l -> l.startsWith("SHEET_DEAD_OR_ALIVE")).count(), lines.toString());
	}

	@Test
	@DisplayName("Recognized line for a district at or over Recognized, Dead or Alive line over Dead_Or_Alive (not both)")
	void thresholdLines() {
		List<String> lines = RapSheet.lines(messages, "Steve",
		                                    List.of(district("Market", 1200, 12000, "Kill_Cop", 8),
		                                            district("Docks", 100, 1000, "Car_Theft", 1),
		                                            district("Northside", 99, 999, "Car_Theft", 1)),
		                                    RecordFixture.spec(), null);

		assertTrue(lines.contains("SHEET_DEAD_OR_ALIVE{bounty=12,000, district=Market}"), lines.toString());
		assertTrue(lines.contains("SHEET_RECOGNIZED{district=Docks}"), lines.toString());
		assertEquals(1, lines.stream().filter(l -> l.startsWith("SHEET_DEAD_OR_ALIVE")).count());
		assertEquals(1, lines.stream().filter(l -> l.startsWith("SHEET_RECOGNIZED")).count(), "Market is DoA only");
	}

	@Test
	@DisplayName("Dead_Or_Alive exactly at the line counts; one below is only Recognized")
	void thresholdIsInclusive() {
		List<String> lines = RapSheet.lines(messages, "Steve",
		                                    List.of(district("Market", 1000, 10000, "Kill_Cop", 1),
		                                            district("Docks", 999, 9999, "Kill_Cop", 1)),
		                                    RecordFixture.spec(), null);

		assertTrue(lines.contains("SHEET_DEAD_OR_ALIVE{bounty=10,000, district=Market}"), lines.toString());
		assertTrue(lines.contains("SHEET_RECOGNIZED{district=Docks}"), lines.toString());
	}

	@Test
	@DisplayName("thresholds of 0 or Record.Enabled false: no Recognized or Dead or Alive line")
	void zeroThresholdsHideLines() {
		List<CriminalRecord.District> districts = List.of(district("Market", 5000, 50000, "Kill_Cop", 9));

		List<String> off = RapSheet.lines(messages, "Steve", districts,
		                                  RecordFixture.with(true, 10.0, 0, 0, 0.25, 1.0), null);
		List<String> disabled = RapSheet.lines(messages, "Steve", districts,
		                                       RecordFixture.with(false, 10.0, 1000, 10000, 0.25, 1.0), null);

		assertTrue(off.stream().noneMatch(l -> l.startsWith("SHEET_RECOGNIZED") || l.startsWith("SHEET_DEAD_OR_ALIVE")),
		           off.toString());
		assertTrue(disabled.stream().noneMatch(l -> l.startsWith("SHEET_RECOGNIZED") ||
		                                            l.startsWith("SHEET_DEAD_OR_ALIVE")), disabled.toString());
	}

	@Test
	@DisplayName("'Pay off at <station>' is the last line, only when a station is known and something is owed")
	void payOffLine() {
		List<CriminalRecord.District> owing = List.of(district("Market", 300, 3000, "Kill_Cop", 2));

		List<String> withStation = RapSheet.lines(messages, "Steve", owing, RecordFixture.spec(), "Northside Station");
		List<String> noStation   = RapSheet.lines(messages, "Steve", owing, RecordFixture.spec(), null);
		List<String> nothingOwed = RapSheet.lines(messages, "Steve", List.of(district("Market", 300, 0, "Kill_Cop", 2)),
		                                          RecordFixture.spec(), "Northside Station");

		assertEquals("SHEET_PAY_AT{station=Northside Station}", withStation.get(withStation.size() - 1));
		assertTrue(noStation.stream().noneMatch(l -> l.startsWith("SHEET_PAY_AT")), noStation.toString());
		assertTrue(nothingOwed.stream().noneMatch(l -> l.startsWith("SHEET_PAY_AT")), nothingOwed.toString());
	}

	@Test
	@DisplayName("a served district stays as a row with bounty 0 and raises no threshold line")
	void servedRowStaysWithZero() {
		List<String> lines = RapSheet.lines(messages, "Steve", List.of(district("Market", 300, 0, "Kill_Cop", 2)),
		                                    RecordFixture.spec(), null);

		assertEquals(List.of("SHEET_HEADER{player=Steve}",
		                     "SHEET_ROW{bounty=0, crimes=Kill_Cop x2, district=Market, heat=300}"), lines);
	}

	@Test
	@DisplayName("no district at all: exactly one empty-sheet line")
	void emptySheet() {
		assertEquals(List.of("SHEET_EMPTY{player=Steve}"),
		             RapSheet.lines(messages, "Steve", List.of(), RecordFixture.spec(), "Northside Station"));
	}
}

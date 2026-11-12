package org.luckyraven.gangland.copsncrooks.record;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.StringReader;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link RecordSettings} (0.22.0, D-22-29): the {@code Record} block of {@code copsncrooks/record.yml}. The recognized
 * lane reads {@code recognized()}, {@code deadOrAlive()}, {@code recognizeSightRange()},
 * {@code recognizeCooldownSeconds()}, {@code recognizedActive()} and {@code deadOrAliveActive()}; its test
 * {@code RecordSettingsTest#zeroThresholdsSwitchOff} is this class's.
 */
@DisplayName("RecordSettings - the Record block")
class RecordSettingsTest {

	private static final RecordSettings SPEC = new RecordSettings(true, 10.0, 1000, 10000, 0.25, "City", 8.0, 1.0, 24.0,
	                                                              120);

	private static NodeReader file(String yaml, ConfigReport report) {
		return NodeReader.of(new ConfigParser().parse(Path.of("record.yml"), new StringReader(yaml), report).root(),
		                     report);
	}

	@Test
	@DisplayName("DEFAULT is the spec: on, 10 per heat, Recognized 1000, Dead_Or_Alive 10000, 25% a day, 'City', radius 8, x1.0, sight 24, cooldown 120")
	void defaultIsTheSpec() {
		assertEquals(SPEC, RecordSettings.DEFAULT);
	}

	@Test
	@DisplayName("no file, no Record block or no keys: the defaults")
	void missingGivesDefaults() {
		assertEquals(SPEC, RecordSettings.parse(null));
		assertEquals(SPEC, RecordSettings.parse(file("Other:\n   Enabled: false\n", new ConfigReport())));
		assertEquals(SPEC, RecordSettings.parse(file("Record:\n   Enabled: true\n", new ConfigReport())));
	}

	@Test
	@DisplayName("every key is read, with no issue reported")
	void readsEveryKey() {
		ConfigReport report = new ConfigReport();

		RecordSettings parsed = RecordSettings.parse(file("""
				Record:
				   Enabled: false
				   Bounty_Per_Heat: 5.5
				   Recognized: 500
				   Dead_Or_Alive: 7000
				   Cool_Share_Per_Day: 0.5
				   No_District: Wilds
				   Payoff:
				      Station_Radius: 12.5
				      Multiplier: 1.5
				   Recognize:
				      Sight_Range: 30.0
				      Cooldown_Seconds: 60
				""", report));

		assertEquals(new RecordSettings(false, 5.5, 500, 7000, 0.5, "Wilds", 12.5, 1.5, 30.0, 60), parsed);
		assertTrue(report.issues().isEmpty(), report.issues().toString());
	}

	@Test
	@DisplayName("out-of-range values fall back to the default with one config.range report each: Cool_Share_Per_Day outside 0..1, negative Bounty_Per_Heat, Station_Radius, Multiplier")
	void outOfRangeFallsBack() {
		ConfigReport report = new ConfigReport();

		RecordSettings parsed = RecordSettings.parse(file("""
				Record:
				   Bounty_Per_Heat: -1
				   Cool_Share_Per_Day: 1.5
				   Payoff:
				      Station_Radius: -3
				      Multiplier: -2
				""", report));

		assertEquals(SPEC, parsed);
		assertEquals(4, report.issues().stream().filter(i -> "config.range".equals(i.code())).count(),
		             report.issues().toString());
	}

	@Test
	@DisplayName("Cool_Share_Per_Day 0 (never cools) and 1 (cools fully on day one) are allowed")
	void coolShareBounds() {
		assertEquals(0.0, RecordSettings.parse(file("Record:\n   Cool_Share_Per_Day: 0\n", new ConfigReport()))
		                                .coolSharePerDay());
		assertEquals(1.0, RecordSettings.parse(file("Record:\n   Cool_Share_Per_Day: 1\n", new ConfigReport()))
		                                .coolSharePerDay());
	}

	@Test
	@DisplayName("a blank No_District falls back to City")
	void blankNoDistrict() {
		assertEquals("City", RecordSettings.parse(file("Record:\n   No_District: \"\"\n", new ConfigReport()))
		                                   .noDistrict());
	}

	@Test
	@DisplayName("thresholds of 0 or less, or Enabled false, switch Recognized and Dead or Alive off (P-RECOG-3)")
	void zeroThresholdsSwitchOff() {
		assertTrue(SPEC.recognizedActive());
		assertTrue(SPEC.deadOrAliveActive());
		assertFalse(RecordFixture.with(true, 10.0, 0, 10000, 0.25, 1.0).recognizedActive());
		assertTrue(RecordFixture.with(true, 10.0, 0, 10000, 0.25, 1.0).deadOrAliveActive());
		assertFalse(RecordFixture.with(true, 10.0, 1000, -5, 0.25, 1.0).deadOrAliveActive());
		assertFalse(RecordFixture.with(false, 10.0, 1000, 10000, 0.25, 1.0).recognizedActive());
		assertFalse(RecordFixture.with(false, 10.0, 1000, 10000, 0.25, 1.0).deadOrAliveActive());
	}

	@Test
	@DisplayName("Source.reading re-parses the file on every get: an edited and reloaded file is seen at once")
	void sourceIsLive() {
		AtomicReference<String> yaml   = new AtomicReference<>("Record:\n   Bounty_Per_Heat: 2\n");
		RecordSettings.Source   source = RecordSettings.Source.reading(() -> file(yaml.get(), new ConfigReport()));

		assertEquals(2.0, source.get().bountyPerHeat());

		yaml.set("Record:\n   Bounty_Per_Heat: 3\n");

		assertEquals(3.0, source.get().bountyPerHeat());
	}

	@Test
	@DisplayName("Source.reading with no file loaded (reader null) gives the defaults")
	void sourceWithoutFile() {
		assertEquals(SPEC, RecordSettings.Source.reading(() -> null).get());
	}
}

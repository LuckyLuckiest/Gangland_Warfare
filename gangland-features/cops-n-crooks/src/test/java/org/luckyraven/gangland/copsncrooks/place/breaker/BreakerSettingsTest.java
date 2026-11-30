package org.luckyraven.gangland.copsncrooks.place.breaker;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.StringReader;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link BreakerSettings} (0.22.0 lane breakers, D-22-56): the {@code Breakers} block of {@code copsncrooks/breakers.yml}. */
@DisplayName("BreakerSettings - the Breakers block")
class BreakerSettingsTest {

	private static final BreakerSettings SPEC = new BreakerSettings(true, 90, 6.0, 2, 5, 4.0, 400, true, true);

	private static NodeReader file(String yaml, ConfigReport report) {
		return NodeReader.of(new ConfigParser().parse(Path.of("breakers.yml"), new StringReader(yaml), report).root(),
		                     report);
	}

	@Test
	@DisplayName("DEFAULT is the spec: on, rebuild 90 s, radius 6, Slowness II for 5 s, 4 damage, 400 blocks, arrows and bullets")
	void defaultIsTheSpec() {
		assertEquals(SPEC, BreakerSettings.DEFAULT);
	}

	@Test
	@DisplayName("no file, no Breakers block or no keys: the defaults")
	void missingGivesDefaults() {
		assertEquals(SPEC, BreakerSettings.parse(null));
		assertEquals(SPEC, BreakerSettings.parse(file("Other:\n   Enabled: false\n", new ConfigReport())));
		assertEquals(SPEC, BreakerSettings.parse(file("Breakers:\n   Enabled: true\n", new ConfigReport())));
	}

	@Test
	@DisplayName("every key is read, with no issue reported")
	void readsEveryKey() {
		ConfigReport report = new ConfigReport();

		BreakerSettings parsed = BreakerSettings.parse(file("""
				Breakers:
				   Enabled: false
				   Restore_Seconds: 30
				   Stun_Radius: 3.5
				   Slowness_Level: 3
				   Slowness_Seconds: 8
				   Damage: 1.5
				   Max_Blocks: 50
				   Arrow_Trigger: false
				   Bullet_Trigger: false
				""", report));

		assertEquals(new BreakerSettings(false, 30, 3.5, 3, 8, 1.5, 50, false, false), parsed);
		assertTrue(report.issues().isEmpty(), report.issues().toString());
	}

	@Test
	@DisplayName("out-of-range values fall back to the default with one report each: Restore_Seconds, Slowness_Level, Slowness_Seconds, Max_Blocks below 1; Stun_Radius, Damage below 0")
	void outOfRangeFallsBack() {
		ConfigReport report = new ConfigReport();

		BreakerSettings parsed = BreakerSettings.parse(file("""
				Breakers:
				   Restore_Seconds: 0
				   Stun_Radius: -1.0
				   Slowness_Level: 0
				   Slowness_Seconds: -5
				   Damage: -2.0
				   Max_Blocks: 0
				""", report));

		assertEquals(SPEC, parsed);
		assertEquals(6, report.issues().size(), report.issues().toString());
	}

	@Test
	@DisplayName("a zero Damage and a zero Stun_Radius are valid (stun off, the structure still falls)")
	void zeroDamageAndRadiusAreValid() {
		ConfigReport report = new ConfigReport();

		BreakerSettings parsed = BreakerSettings.parse(file("Breakers:\n   Damage: 0.0\n   Stun_Radius: 0.0\n", report));

		assertEquals(0.0, parsed.damage());
		assertEquals(0.0, parsed.stunRadius());
		assertTrue(report.issues().isEmpty(), report.issues().toString());
	}

	@Test
	@DisplayName("a value of the wrong type falls back to its default; the other keys are still read")
	void wrongTypeFallsBack() {
		BreakerSettings parsed = BreakerSettings.parse(
				file("Breakers:\n   Restore_Seconds: soon\n   Max_Blocks: 12\n", new ConfigReport()));

		assertEquals(90, parsed.restoreSeconds());
		assertEquals(12, parsed.maxBlocks());
	}

	@Test
	@DisplayName("Source.reading parses the file on every call, so a reloaded file is seen at once")
	void sourceIsLive() {
		AtomicReference<NodeReader> current = new AtomicReference<>(file("Breakers:\n   Restore_Seconds: 10\n",
		                                                                 new ConfigReport()));
		BreakerSettings.Source source = BreakerSettings.Source.reading(current::get);

		assertEquals(10, source.get().restoreSeconds());

		current.set(file("Breakers:\n   Restore_Seconds: 20\n", new ConfigReport()));

		assertEquals(20, source.get().restoreSeconds());
	}
}

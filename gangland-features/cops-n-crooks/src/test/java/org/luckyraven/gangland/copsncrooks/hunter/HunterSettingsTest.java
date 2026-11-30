package org.luckyraven.gangland.copsncrooks.hunter;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 0.22.0 hunters.yml: the record, its in-code default (equal to the shipped file), the parse and the tier pick. */
@DisplayName("HunterSettings")
class HunterSettingsTest {

	static final HunterSettings SHIPPED = new HunterSettings(true, "bounty_hunter",
	                                                         List.of(new HunterSettings.Tier(1000, 2),
	                                                                 new HunterSettings.Tier(4000, 3),
	                                                                 new HunterSettings.Tier(12000, 4)),
	                                                         new HunterSettings.Spawn(60.0, 90.0, 70.0), 600, 180, 4.0);

	/** Parses {@code yaml}; the caller asserts the report AFTER {@code HunterSettings.parse} has read the keys. */
	static NodeReader read(String yaml, ConfigReport report) {
		return NodeReader.of(new ConfigParser().parse(Path.of("hunters.yml"), new StringReader(yaml), report).root(), report);
	}

	static NodeReader read(String yaml) {
		return read(yaml, new ConfigReport());
	}

	@Test
	@DisplayName("DEFAULT equals the shipped file: enabled, bounty_hunter, tiers 1000/4000/12000 -> 2/3/4, ring 60/90/70, 600 s, 180 s, 4.0")
	void defaultEqualsShipped() {
		assertEquals(SHIPPED, HunterSettings.DEFAULT);
	}

	@Test
	@DisplayName("a null root, or a file with no Hunters block, is the default")
	void missingBlockIsDefault() {
		assertEquals(HunterSettings.DEFAULT, HunterSettings.parse(null));
		assertEquals(HunterSettings.DEFAULT, HunterSettings.parse(read("Other:\n   Key: 1\n")));
	}

	@Test
	@DisplayName("a partial file keeps the default for every missing key")
	void partialFileKeepsDefaults() {
		ConfigReport   report = new ConfigReport();
		HunterSettings parsed = HunterSettings.parse(read("Hunters:\n   Cooldown_Seconds: 30\n", report));

		assertTrue(report.isEmpty(), () -> "issues: " + report.issues());
		assertEquals(30, parsed.cooldownSeconds());
		assertEquals(new HunterSettings(true, "bounty_hunter", SHIPPED.tiers(), SHIPPED.spawn(), 30, 180, 4.0), parsed);
	}

	@Test
	@DisplayName("every key is read: enabled, type, tiers, ring, cooldown, give-up, capture radius")
	void everyKeyIsRead() {
		String yaml = """
		              Hunters:
		                 Enabled: false
		                 Type: gang_member
		                 Tiers:
		                    1:
		                       Bounty: 50
		                       Size: 1
		                    2:
		                       Bounty: 500
		                       Size: 5
		                 Spawn:
		                    Min_Distance: 40.0
		                    Max_Distance: 55.0
		                    Phase1_Min_Distance: 48.0
		                 Cooldown_Seconds: 12
		                 Give_Up_Seconds: 34
		                 Capture_Radius: 2.5
		              """;

		ConfigReport   report = new ConfigReport();
		HunterSettings parsed = HunterSettings.parse(read(yaml, report));

		assertTrue(report.isEmpty(), () -> "issues: " + report.issues());
		assertEquals(new HunterSettings(false, "gang_member",
		                                List.of(new HunterSettings.Tier(50, 1), new HunterSettings.Tier(500, 5)),
		                                new HunterSettings.Spawn(40.0, 55.0, 48.0), 12, 34, 2.5), parsed);
	}

	@Test
	@DisplayName("a negative cooldown, give-up or radius is the default, not a negative timer")
	void negativeValuesFallBack() {
		HunterSettings parsed = HunterSettings.parse(
				read("Hunters:\n   Cooldown_Seconds: -1\n   Give_Up_Seconds: -5\n   Capture_Radius: -2.0\n"));

		assertEquals(600, parsed.cooldownSeconds());
		assertEquals(180, parsed.giveUpSeconds());
		assertEquals(4.0, parsed.captureRadius());
	}

	@Test
	@DisplayName("sizeFor: below the lowest tier 0; 1000 -> 2; 3999 -> 2; 4000 -> 3; 11999 -> 3; 12000 and above -> 4")
	void sizeForPicksHighestTierReached() {
		assertEquals(0, SHIPPED.sizeFor(BigDecimal.valueOf(999)));
		assertEquals(2, SHIPPED.sizeFor(BigDecimal.valueOf(1000)));
		assertEquals(2, SHIPPED.sizeFor(BigDecimal.valueOf(3999)));
		assertEquals(3, SHIPPED.sizeFor(BigDecimal.valueOf(4000)));
		assertEquals(3, SHIPPED.sizeFor(BigDecimal.valueOf(11999)));
		assertEquals(4, SHIPPED.sizeFor(BigDecimal.valueOf(12000)));
		assertEquals(4, SHIPPED.sizeFor(BigDecimal.valueOf(1_000_000)));
	}

	@Test
	@DisplayName("sizeFor does not depend on the order the tiers are listed in; no tiers means no posse")
	void sizeForIgnoresTierOrder() {
		HunterSettings shuffled = new HunterSettings(true, "bounty_hunter",
		                                             List.of(new HunterSettings.Tier(12000, 4),
		                                                     new HunterSettings.Tier(1000, 2),
		                                                     new HunterSettings.Tier(4000, 3)),
		                                             SHIPPED.spawn(), 600, 180, 4.0);

		assertEquals(3, shuffled.sizeFor(BigDecimal.valueOf(5000)));
		assertEquals(0, new HunterSettings(true, "bounty_hunter", List.of(), SHIPPED.spawn(), 600, 180, 4.0)
				.sizeFor(BigDecimal.valueOf(1_000_000)));
	}
}

package org.luckyraven.gangland.copsncrooks.npc.police.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.config.ChopperSettings.Part;
import org.luckyraven.gangland.npc.radio.RadioSettings;
import org.luckyraven.keystone.persistence.config.ConfigDocument;
import org.luckyraven.keystone.persistence.config.ConfigIssue;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.MappingNode;
import org.luckyraven.keystone.persistence.config.NodeReader;
import org.luckyraven.keystone.persistence.config.Severity;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.23.0 lane seam: {@link YamlCopConfigProvider} reads {@code Cops.K9}, {@code Cops.Chopper} and {@code Cops.Mounted}
 * into {@link K9Settings}, {@link ChopperSettings} and {@link MountedSettings}. A missing block is the record DEFAULT, a
 * missing key is the DEFAULT component, an out-of-range value is clamped by the record (never the row default), and the
 * eleven new radio kinds are priority / cooldown-bearing whatever an older cops.yml says. The expected numbers are the
 * spec's (SPEC-0.23.0 Config keys), written out here and not read from the DEFAULT constants, except where a test says
 * it pins the constant against the shipped file.
 */
@DisplayName("YamlCopConfigProvider - 0.23.0 heavy-unit blocks")
class YamlCopConfigProviderHeavyUnitsTest {

	private static final String TIERS = """
			   Tiers:
			      1:
			         Display_Name: "&9Officer"
			         Health: 20.0
			         Damage: 2.0
			""";

	/** Radio kind -> Cooldown_Ticks (SPEC sections 1-2). */
	private static final Map<String, Long> COOLDOWN_TICKS = Map.ofEntries(
			Map.entry("K9_Attack", 200L), Map.entry("K9_Track", 200L), Map.entry("K9_Found", 100L),
			Map.entry("K9_Recall", 200L), Map.entry("K9_Back", 0L), Map.entry("K9_Overdue", 0L),
			Map.entry("K9_Down", 0L), Map.entry("Chopper_Up", 600L), Map.entry("Chopper_Spotted", 200L),
			Map.entry("Chopper_Lost", 300L), Map.entry("Chopper_Down", 0L));

	private static final List<String> NEW_PRIORITY = List.of("K9_Found", "K9_Overdue", "K9_Down", "Chopper_Down");

	// ------------------------------------------------------------------------------------------------------ K9

	@Test
	@DisplayName("Cops.K9: every key is read into K9Settings, with an empty report")
	void k9Block_parses() {
		ConfigReport report = new ConfigReport();
		CopConfigProvider provider = parse("""
				Cops:
				   K9:
				      Enabled: false
				      Min_Level: 3
				      Health: 30.0
				      Speed: 1.5
				      Bite_Damage: 6.0
				      Attack_Range: 30.0
				      Bark_Radius: 8.0
				      Scent_Seconds: 90
				      Check_Interval_Seconds: 4
				      Return_Seconds: 50
				      Overdue_Seconds: 25
				      Answer_Radius: 40.0
				""" + TIERS, report);

		assertEquals(new K9Settings(false, 3, 30.0, 1.5, 6.0, 30.0, 8.0, 90, 4, 50, 25, 40.0), provider.getK9Settings());
		assertTrue(report.issues().isEmpty(), () -> "unexpected issues: " + report.issues());
	}

	@Test
	@DisplayName("a K9 block with one key: the other eleven are the spec defaults")
	void k9PartialBlock_missingKeysDefault() {
		CopConfigProvider provider = parse("Cops:\n   K9:\n      Min_Level: 4\n" + TIERS, new ConfigReport());

		assertEquals(new K9Settings(true, 4, 20.0, 1.35, 4.0, 24.0, 6.0, 60, 5, 40, 20, 32.0), provider.getK9Settings());
	}

	@Test
	@DisplayName("a cops.yml without the K9, Chopper and Mounted blocks gives each its spec default (D10)")
	void missingBlocks_giveDefaults() {
		CopConfigProvider provider = parse("Cops:\n" + TIERS, new ConfigReport());

		assertEquals(new K9Settings(true, 2, 20.0, 1.35, 4.0, 24.0, 6.0, 60, 5, 40, 20, 32.0), provider.getK9Settings());
		assertEquals(new ChopperSettings(true, 3, 5, 25.0, 12.0, 30.0, 48.0, 24.0, 100.0, 96.0, 30, 8,
		                                 List.of(new Part("GRAY_CONCRETE", 0, 0.0, 0.0, 0.0, false),
		                                         new Part("GRAY_CONCRETE", 0, 0.0, 0.2, -1.4, true),
		                                         new Part("IRON_TRAPDOOR", 0, 0.0, 0.9, 0.0, false))),
		             provider.getChopperSettings());
		assertEquals(new MountedSettings(true, 2, 1.6, 0.25, 120, 24.0), provider.getMountedSettings());
	}

	@Test
	@DisplayName("K9 clamps through the file: Overdue 1 and Return 2 under Check 5 become 5; Check 0 becomes 1")
	void k9Clamps() {
		CopConfigProvider crossField = parse("""
				Cops:
				   K9:
				      Check_Interval_Seconds: 5
				      Return_Seconds: 2
				      Overdue_Seconds: 1
				""" + TIERS, new ConfigReport());
		assertEquals(5, crossField.getK9Settings().checkIntervalSeconds());
		assertEquals(5, crossField.getK9Settings().returnSeconds());
		assertEquals(5, crossField.getK9Settings().overdueSeconds());

		CopConfigProvider ranges = parse("""
				Cops:
				   K9:
				      Check_Interval_Seconds: 0
				      Min_Level: 9
				      Scent_Seconds: 1000
				      Speed: 9.0
				      Health: 0.0
				      Bark_Radius: 0.0
				""" + TIERS, new ConfigReport());
		assertEquals(1, ranges.getK9Settings().checkIntervalSeconds());
		assertEquals(5, ranges.getK9Settings().minLevel());
		assertEquals(300, ranges.getK9Settings().scentSeconds());
		assertEquals(3.0, ranges.getK9Settings().speed());
		assertEquals(1.0, ranges.getK9Settings().health());
		assertEquals(0.5, ranges.getK9Settings().barkRadius(), "Bark_Radius 0 is clamped to the 0.5 floor, not defaulted to 6");

		CopConfigProvider low = parse("Cops:\n   K9:\n      Scent_Seconds: 1\n      Speed: 0.0\n" + TIERS, new ConfigReport());
		assertEquals(5, low.getK9Settings().scentSeconds());
		assertEquals(0.1, low.getK9Settings().speed(), 1e-9);
	}

	@Test
	@DisplayName("K9Settings clamps on construction, so a lane's own settings are safe too (SPEC clamp column)")
	void k9Record_clampsOnConstruction() {
		K9Settings clamped = new K9Settings(true, 0, 0.0, 9.0, -1.0, 0.0, 6.0, 1, 0, 0, 0, -5.0);

		assertEquals(1, clamped.minLevel());
		assertEquals(1.0, clamped.health());
		assertEquals(3.0, clamped.speed());
		assertEquals(0.0, clamped.biteDamage());
		assertEquals(1.0, clamped.attackRange());
		assertEquals(5, clamped.scentSeconds());
		assertEquals(1, clamped.checkIntervalSeconds());
		assertEquals(1, clamped.returnSeconds());
		assertEquals(1, clamped.overdueSeconds());
		assertEquals(0.0, clamped.answerRadius());
		assertEquals(5, new K9Settings(true, 9, 20.0, 1.35, 4.0, 24.0, 6.0, 60, 5, 40, 20, 32.0).minLevel());
	}

	@Test
	@DisplayName("Bark_Radius must stay above 0 (SPEC: > 0): zero and negative rise to the 0.5 floor, a real value stays")
	void k9BarkRadius_floor() {
		assertEquals(0.5, new K9Settings(true, 2, 20.0, 1.35, 4.0, 24.0, 0.0, 60, 5, 40, 20, 32.0).barkRadius());
		assertEquals(0.5, new K9Settings(true, 2, 20.0, 1.35, 4.0, 24.0, -3.0, 60, 5, 40, 20, 32.0).barkRadius());
		assertEquals(0.5, new K9Settings(true, 2, 20.0, 1.35, 4.0, 24.0, 0.5, 60, 5, 40, 20, 32.0).barkRadius());
		assertEquals(6.0, new K9Settings(true, 2, 20.0, 1.35, 4.0, 24.0, 6.0, 60, 5, 40, 20, 32.0).barkRadius());
	}

	// -------------------------------------------------------------------------------------------------- Chopper

	@Test
	@DisplayName("Cops.Chopper: every key and the Parts list (material string, model data, offsets, small) are read")
	void chopperBlock_parsesParts() {
		ConfigReport report = new ConfigReport();
		CopConfigProvider provider = parse("""
				Cops:
				   Chopper:
				      Enabled: false
				      Min_Level: 4
				      Second_Min_Level: 5
				      Above: 30.0
				      Orbit_Radius: 8.0
				      Orbit_Seconds: 20.0
				      Spawn_Distance: 60.0
				      Beam_Radius: 20.0
				      Health: 80.5
				      Gun_Range: 80.0
				      Search_Time_Bought: 45
				      Crash_Seconds: 6
				      Parts:
				         - Material: LIGHT_GRAY_CONCRETE
				           Custom_Model_Data: 7
				           Right: 0.5
				           Up: 0.25
				           Forward: -1.0
				           Small: true
				         - Material: IRON_TRAPDOOR
				           Custom_Model_Data: 0
				           Right: 0.0
				           Up: 0.9
				           Forward: 0.0
				           Small: false
				""" + TIERS, report);

		assertEquals(new ChopperSettings(false, 4, 5, 30.0, 8.0, 20.0, 60.0, 20.0, 80.5, 80.0, 45, 6,
		                                 List.of(new Part("LIGHT_GRAY_CONCRETE", 7, 0.5, 0.25, -1.0, true),
		                                         new Part("IRON_TRAPDOOR", 0, 0.0, 0.9, 0.0, false))),
		             provider.getChopperSettings());
		assertTrue(report.issues().isEmpty(), () -> "unexpected issues: " + report.issues());
	}

	@Test
	@DisplayName("Cops.Chopper.Model: an absent key reads as null, an empty one as an empty string, a value as itself")
	void chopperModelKey() {
		assertNull(parse("Cops:\n   Chopper:\n      Enabled: true\n" + TIERS, new ConfigReport())
				.getChopperSettings().model());
		assertEquals("", parse("Cops:\n   Chopper:\n      Model: \"\"\n" + TIERS, new ConfigReport())
				.getChopperSettings().model());
		assertEquals("sofa", parse("Cops:\n   Chopper:\n      Model: sofa\n" + TIERS, new ConfigReport())
				.getChopperSettings().model());
	}

	@Test
	@DisplayName("a Cops.Chopper with no Types, Type or Second_Type is read exactly as before the types")
	void chopperWithoutTypes_asBefore() {
		ConfigReport report = new ConfigReport();
		ChopperSettings chopper = parse("""
				Cops:
				   Chopper:
				      Above: 30.0
				      Orbit_Radius: 8.0
				      Orbit_Seconds: 20.0
				      Beam_Radius: 20.0
				      Health: 80.0
				      Model: sofa
				""" + TIERS, report).getChopperSettings();

		assertEquals(new ChopperSettings(true, 3, 5, 30.0, 8.0, 20.0, 48.0, 20.0, 80.0, 96.0, 30, 8,
		                                 ChopperSettings.DEFAULT.parts(), "sofa"), chopper);
		assertTrue(report.issues().isEmpty(), () -> "unexpected issues: " + report.issues());
	}

	private static final String TYPES = """
			Cops:
			   Chopper:
			      Above: 30.0
			      Beam_Radius: 20.0
			      Health: 80.0
			      Type: small
			      Second_Type: big
			      Types:
			         small:
			            Health: 60
			         big:
			            Model: heavy_chopper
			            Health: 250.0
			            Callsign: "Air Two"
			            Speed: 9.0
			            Above: 40.0
			            Orbit_Radius: 20.0
			            Orbit_Seconds: 45.0
			            Beam_Radius: 32.0
			""";

	@Test
	@DisplayName("Cops.Chopper.Types: Type and Second_Type name the helicopters' types; a key left out takes the plain value, Speed 12 and Air One")
	void chopperTypes_parse() {
		ConfigReport    report  = new ConfigReport();
		ChopperSettings chopper = parse(TYPES + TIERS, report).getChopperSettings();

		assertEquals(new ChopperSettings.Type("small", null, 60.0, "Air One", 12.0, 30.0, 12.0, 30.0, 20.0), chopper.type(1));
		assertEquals(new ChopperSettings.Type("big", "heavy_chopper", 250.0, "Air Two", 9.0, 40.0, 20.0, 45.0, 32.0),
		             chopper.type(2));
		assertEquals(80.0, chopper.health());
		assertTrue(report.issues().isEmpty(), () -> "unexpected issues: " + report.issues());
	}

	@Test
	@DisplayName("a type without Model flies the plain Model")
	void chopperType_inheritsModel() {
		ChopperSettings chopper = parse(TYPES.replace("      Above: 30.0\n", "      Above: 30.0\n      Model: sofa\n")
		                                + TIERS, new ConfigReport()).getChopperSettings();

		assertEquals("small", chopper.type(1).id());
		assertEquals("sofa", chopper.type(1).model());
		assertEquals("heavy_chopper", chopper.type(2).model());
	}

	@Test
	@DisplayName("Second_Type left out: the second helicopter uses the plain values, with no warning")
	void chopperSecondTypeAbsent_plainValues() {
		ConfigReport    report  = new ConfigReport();
		ChopperSettings chopper = parse(TYPES.replace("      Second_Type: big\n", "") + TIERS, report).getChopperSettings();

		assertEquals("small", chopper.type(1).id());
		assertEquals(new ChopperSettings.Type("", null, 80.0, "Air One", 12.0, 30.0, 12.0, 30.0, 20.0), chopper.type(2));
		assertTrue(report.issues().isEmpty(), () -> "unexpected issues: " + report.issues());
	}

	@Test
	@DisplayName("an unknown type id is one warning that names it, and that helicopter uses the plain values")
	void chopperUnknownType_warnsOnce() {
		ConfigReport    report  = new ConfigReport();
		ChopperSettings chopper = parse(TYPES.replace("Second_Type: big", "Second_Type: huge") + TIERS, report)
				.getChopperSettings();

		assertEquals("small", chopper.type(1).id());
		assertEquals("", chopper.type(2).id());
		assertEquals(80.0, chopper.type(2).health());
		assertEquals(1, report.issues().size(), () -> "expected one warning, got " + report.issues());
		ConfigIssue issue = report.issues().get(0);
		assertEquals(Severity.WARNING, issue.severity());
		assertTrue(issue.path().contains("Cops.Chopper.Second_Type") && issue.message().contains("huge"), issue::toString);
	}

	@Test
	@DisplayName("the same unknown id for both helicopters is still one warning, also with no Types at all")
	void chopperUnknownTypeTwice_warnsOnce() {
		ConfigReport    report  = new ConfigReport();
		ChopperSettings chopper = parse("Cops:\n   Chopper:\n      Type: huge\n      Second_Type: huge\n" + TIERS, report)
				.getChopperSettings();

		assertEquals(ChopperSettings.DEFAULT, chopper);
		assertEquals(1, report.issues().size(), () -> "expected one warning, got " + report.issues());
	}

	@Test
	@DisplayName("a type's values clamp to the plain keys' ranges, Speed to 1..20; NaN and a blank Callsign are the defaults")
	void chopperType_clamps() {
		ChopperSettings.Type low  = new ChopperSettings.Type("t", null, -4.0, " ", 0.0, 1.0, -1.0, 1.0, 0.0);
		ChopperSettings.Type high = new ChopperSettings.Type("t", null, Double.NaN, null, 99.0, 100.0, 100.0, 30.0, 24.0);

		assertEquals(new ChopperSettings.Type("t", null, 1.0, "Air One", 1.0, 8.0, 0.0, 5.0, 1.0), low);
		assertEquals(new ChopperSettings.Type("t", null, 100.0, "Air One", 20.0, 64.0, 48.0, 30.0, 24.0), high);
		assertEquals(12.0, new ChopperSettings.Type("t", null, 60.0, "x", Double.NaN, 25.0, 12.0, 30.0, 24.0).speed());
	}

	@Test
	@DisplayName("the shipped scout type, which no helicopter uses by default: small health, fast, a tighter orbit, Air Three")
	void bundledCopsYml_scoutType() throws IOException {
		String yaml = resource("copsncrooks/cops.yml").replace("\r\n", "\n");
		assertTrue(yaml.contains("\n      Type: patrol\n"), "the shipped Type is patrol");
		ConfigReport report = new ConfigReport();

		assertEquals(new ChopperSettings.Type("scout", "scout_chopper", 60.0, "Air Three", 16.0, 25.0, 8.0, 15.0, 24.0),
		             parse(yaml.replace("\n      Type: patrol\n", "\n      Type: scout\n"), report).getChopperSettings().type(1));
		assertTrue(report.issues().isEmpty(), () -> "bundled cops.yml has issues: " + report.issues());
	}

	@Test
	@DisplayName("a part outside the helicopter box is dropped with one warning; the valid parts stay")
	void chopperPartOutsideBox_dropped() {
		ConfigReport report = new ConfigReport();
		CopConfigProvider provider = parse("""
				Cops:
				   Chopper:
				      Parts:
				         - Material: GRAY_CONCRETE
				           Right: 0.0
				           Up: 0.0
				           Forward: 0.0
				         - Material: IRON_TRAPDOOR
				           Right: 0.0
				           Up: 0.0
				           Forward: 2.0
				         - Material: GRAY_CONCRETE
				           Right: 0.0
				           Up: 0.2
				           Forward: -1.4
				""" + TIERS, report);

		List<Part> parts = provider.getChopperSettings().parts();
		assertEquals(2, parts.size());
		assertEquals("GRAY_CONCRETE", parts.get(0).material());
		assertEquals(-1.4, parts.get(1).forward(), 1e-9);
		assertEquals(1, report.issues().stream().filter(i -> i.path() != null && i.path().contains("Parts")).count(),
		             () -> "expected one warning at Parts, got " + report.issues());
	}

	@Test
	@DisplayName("the box is half width 1.5 and half height 1.0: |right| or |forward| above 1.5 and |up| above 1.0 drop; the edges stay")
	void chopperBox_edgesStay_overshootsDrop() {
		CopConfigProvider provider = parse("""
				Cops:
				   Chopper:
				      Parts:
				         - Material: GRAY_CONCRETE
				           Right: 1.5
				           Up: 1.0
				           Forward: -1.5
				         - Material: GRAY_CONCRETE
				           Right: -1.6
				           Up: 0.0
				           Forward: 0.0
				         - Material: GRAY_CONCRETE
				           Right: 0.0
				           Up: -1.1
				           Forward: 0.0
				""" + TIERS, new ConfigReport());

		assertEquals(1, provider.getChopperSettings().parts().size());
		assertEquals(1.5, provider.getChopperSettings().parts().get(0).right(), 1e-9);
	}

	@Test
	@DisplayName("Second_Min_Level: 0 stays 0 (never); a value under Min_Level rises to Min_Level; 9 caps at 5")
	void chopperSecondLevel_zeroMeansNever() {
		assertEquals(0, parse("Cops:\n   Chopper:\n      Second_Min_Level: 0\n" + TIERS, new ConfigReport())
				.getChopperSettings().secondMinLevel());
		assertEquals(3, parse("Cops:\n   Chopper:\n      Min_Level: 3\n      Second_Min_Level: 2\n" + TIERS, new ConfigReport())
				.getChopperSettings().secondMinLevel());
		assertEquals(5, parse("Cops:\n   Chopper:\n      Second_Min_Level: 9\n" + TIERS, new ConfigReport())
				.getChopperSettings().secondMinLevel());
	}

	@Test
	@DisplayName("Cops.Chopper.Health: absent is 100, a value is read as weapon damage")
	void chopperHealth_defaultsTo100() {
		ConfigReport report = new ConfigReport();

		assertEquals(100.0, parse("Cops:\n   Chopper:\n      Enabled: true\n" + TIERS, report).getChopperSettings().health());
		assertEquals(100.0, ChopperSettings.DEFAULT.health());
		assertEquals(42.5, parse("Cops:\n   Chopper:\n      Health: 42.5\n" + TIERS, report).getChopperSettings().health());
		assertTrue(report.issues().isEmpty(), () -> "unexpected issues: " + report.issues());
	}

	@Test
	@DisplayName("an old Cops.Chopper.Hit_Points is not read: the default Health 100 and one warning that names both keys")
	void chopperLegacyHitPoints_warnsOnceAndKeepsTheDefault() {
		ConfigReport report = new ConfigReport();

		CopConfigProvider provider = parse("Cops:\n   Chopper:\n      Hit_Points: 15\n" + TIERS, report);

		assertEquals(100.0, provider.getChopperSettings().health());
		List<ConfigIssue> issues = report.issues();
		assertEquals(1, issues.size(), () -> "expected one warning, got " + issues);
		assertEquals(Severity.WARNING, issues.get(0).severity());
		assertTrue(issues.get(0).path().contains("Cops.Chopper.Hit_Points"), issues::toString);
		assertTrue(issues.get(0).message().contains("Health"), issues::toString);
	}

	@Test
	@DisplayName("Cops.Chopper.Health below 1 is clamped to 1, NaN keeps the default 100")
	void chopperHealth_clamped() {
		assertEquals(1.0, new ChopperSettings(true, 3, 5, 25.0, 12.0, 30.0, 48.0, 24.0, -4.0, 96.0, 30, 8, List.of()).health());
		assertEquals(100.0, new ChopperSettings(true, 3, 5, 25.0, 12.0, 30.0, 48.0, 24.0, Double.NaN, 96.0, 30, 8, List.of()).health());
	}

	@Test
	@DisplayName("ChopperSettings clamps on construction (SPEC clamp column)")
	void chopperRecord_clampsOnConstruction() {
		ChopperSettings low  = new ChopperSettings(true, 0, 0, 1.0, -1.0, 1.0, 5.0, 0.0, 0, 1.0, -5, 0, List.of());
		ChopperSettings high = new ChopperSettings(true, 9, 9, 100.0, 100.0, 30.0, 500.0, 24.0, 15, 96.0, 30, 8, List.of());

		assertEquals(1, low.minLevel());
		assertEquals(0, low.secondMinLevel());
		assertEquals(8.0, low.above());
		assertEquals(0.0, low.orbitRadius());
		assertEquals(5.0, low.orbitSeconds());
		assertEquals(16.0, low.spawnDistance());
		assertEquals(1.0, low.beamRadius());
		assertEquals(1.0, low.health());
		assertEquals(8.0, low.gunRange());
		assertEquals(0, low.searchTimeBought());
		assertEquals(1, low.crashSeconds());
		assertEquals(5, high.minLevel());
		assertEquals(5, high.secondMinLevel());
		assertEquals(64.0, high.above());
		assertEquals(48.0, high.orbitRadius());
		assertEquals(96.0, high.spawnDistance());
	}

	@Test
	@DisplayName("ChopperSettings parts: null becomes an empty list, and the list is a defensive immutable copy")
	void chopperRecord_partsNullAndCopy() {
		ChopperSettings none = new ChopperSettings(true, 3, 5, 25.0, 12.0, 30.0, 48.0, 24.0, 15, 96.0, 30, 8, null);
		assertEquals(List.of(), none.parts());

		List<Part> source = new ArrayList<>(List.of(new Part("GRAY_CONCRETE", 0, 0.0, 0.0, 0.0, false)));
		ChopperSettings copied = new ChopperSettings(true, 3, 5, 25.0, 12.0, 30.0, 48.0, 24.0, 15, 96.0, 30, 8, source);
		source.add(new Part("IRON_TRAPDOOR", 0, 0.0, 0.9, 0.0, false));

		assertEquals(1, copied.parts().size(), "a later change to the caller's list must not reach the record");
		assertThrows(UnsupportedOperationException.class,
		             () -> copied.parts().add(new Part("IRON_TRAPDOOR", 0, 0.0, 0.9, 0.0, false)));
	}

	@Test
	@DisplayName("a Chopper block without Parts keeps the three DEFAULT parts (never an invisible chopper)")
	void chopperPartsMissing_defaultParts() {
		ConfigReport report = new ConfigReport();
		ChopperSettings chopper = parse("Cops:\n   Chopper:\n      Min_Level: 4\n" + TIERS, report).getChopperSettings();

		assertEquals(4, chopper.minLevel());
		assertEquals(List.of(new Part("GRAY_CONCRETE", 0, 0.0, 0.0, 0.0, false),
		                     new Part("GRAY_CONCRETE", 0, 0.0, 0.2, -1.4, true),
		                     new Part("IRON_TRAPDOOR", 0, 0.0, 0.9, 0.0, false)), chopper.parts());
		assertTrue(report.issues().isEmpty(), () -> "unexpected issues: " + report.issues());
	}

	// -------------------------------------------------------------------------------------------------- Mounted

	@Test
	@DisplayName("Cops.Mounted: every key is read (Remount_Radius too); Knock_Off_Chance clamps to 0..1, Free_Horse_Seconds to at least 10 and Remount_Radius to 0..64")
	void mountedBlock_parses() {
		ConfigReport report = new ConfigReport();
		CopConfigProvider provider = parse("""
				Cops:
				   Mounted:
				      Enabled: false
				      Min_Level: 3
				      Speed: 2.0
				      Knock_Off_Chance: 0.5
				      Free_Horse_Seconds: 60
				      Remount_Radius: 10.0
				""" + TIERS, report);

		assertEquals(new MountedSettings(false, 3, 2.0, 0.5, 60, 10.0), provider.getMountedSettings());
		assertTrue(report.issues().isEmpty(), () -> "unexpected issues: " + report.issues());

		MountedSettings clamped = parse("""
				Cops:
				   Mounted:
				      Min_Level: 9
				      Speed: 9.0
				      Knock_Off_Chance: 2.0
				      Free_Horse_Seconds: 1
				      Remount_Radius: 99.0
				""" + TIERS, new ConfigReport()).getMountedSettings();
		assertEquals(5, clamped.minLevel());
		assertEquals(3.0, clamped.speed());
		assertEquals(1.0, clamped.knockOffChance());
		assertEquals(10, clamped.freeHorseSeconds());
		assertEquals(64.0, clamped.remountRadius());
		assertEquals(0.0, parse("""
				Cops:
				   Mounted:
				      Remount_Radius: -3.0
				""" + TIERS, new ConfigReport()).getMountedSettings().remountRadius());
		assertEquals(0.0, new MountedSettings(true, 2, 0.0, -1.0, 120, 24.0).knockOffChance());
		assertEquals(0.1, new MountedSettings(true, 2, 0.0, -1.0, 120, 24.0).speed(), 1e-9);
	}

	@Test
	@DisplayName("Remount_Radius (C-81): default 24, clamped 0..64 by the record, 0 kept as 'never remount', last component of MountedSettings")
	void mountedRemountRadius_defaultAndClamp() {
		assertEquals(24.0, MountedSettings.DEFAULT.remountRadius());
		assertEquals(0.0, new MountedSettings(true, 2, 1.6, 0.25, 120, -5.0).remountRadius());
		assertEquals(0.0, new MountedSettings(true, 2, 1.6, 0.25, 120, 0.0).remountRadius());
		assertEquals(64.0, new MountedSettings(true, 2, 1.6, 0.25, 120, 200.0).remountRadius());
		assertEquals(64.0, new MountedSettings(true, 2, 1.6, 0.25, 120, 64.0).remountRadius());
		assertEquals(30.5, new MountedSettings(true, 2, 1.6, 0.25, 120, 30.5).remountRadius());

		// an older Mounted block without the key keeps every other key and the default radius
		ConfigReport report = new ConfigReport();
		MountedSettings old = parse("""
				Cops:
				   Mounted:
				      Enabled: false
				      Free_Horse_Seconds: 60
				""" + TIERS, report).getMountedSettings();
		assertEquals(24.0, old.remountRadius());
		assertEquals(60, old.freeHorseSeconds());
		assertFalse(old.enabled());
		assertTrue(report.issues().isEmpty(), () -> "unexpected issues: " + report.issues());

		// Remount_Radius: 0 in a file is read as 0, not replaced by the default
		assertEquals(0.0, parse("""
				Cops:
				   Mounted:
				      Remount_Radius: 0
				""" + TIERS, new ConfigReport()).getMountedSettings().remountRadius());
	}

	// ----------------------------------------------------------------------------------------------- radio kinds

	@Test
	@DisplayName("an old Radio.Priority without the K9 and Chopper keys still makes K9_Found, K9_Overdue, K9_Down and Chopper_Down priority")
	void priorityKeys_presentWithOldList() {
		RadioSettings old = parse("Cops:\n   Radio:\n      Priority:\n         - \"Contact\"\n" + TIERS, new ConfigReport())
				.getRadioSettings();
		RadioSettings none = parse("Cops:\n" + TIERS, new ConfigReport()).getRadioSettings();

		assertTrue(old.isPriority("Contact"));
		for (String key : NEW_PRIORITY) {
			assertTrue(old.isPriority(key), "old list: " + key);
			assertTrue(none.isPriority(key), "no Radio block: " + key);
		}
		assertFalse(old.isPriority("K9_Attack"), "a chatty line is not priority");
		assertFalse(old.isPriority("Chopper_Up"));
	}

	@Test
	@DisplayName("an old Cooldown_Ticks block without the eleven keys still gives each its code-default cooldown")
	void cooldowns_defaultWithOldFile() {
		RadioSettings old = parse("Cops:\n   Radio:\n      Cooldown_Ticks:\n         Contact: 160\n" + TIERS,
		                          new ConfigReport()).getRadioSettings();

		for (Map.Entry<String, Long> entry : COOLDOWN_TICKS.entrySet()) {
			assertEquals(entry.getValue() * 50L, old.cooldownFor(entry.getKey()), "old file " + entry.getKey());
			assertEquals(entry.getValue() * 50L, CopConfigProvider.COP_RADIO_DEFAULTS.cooldownFor(entry.getKey()),
			             "code default " + entry.getKey());
		}
	}

	/** 0.24.0: the car and arrest kinds -> Cooldown_Ticks. */
	private static final Map<String, Long> CAR_COOLDOWN_TICKS = Map.of(
			"Vehicle_Pursuit", 400L, "Suspect_Bailed", 200L, "Roadblock_Set", 200L, "Spikes_Hit", 0L,
			"Pull_Over_Fled", 200L, "Out_Of_Car", 0L, "Cuffing", 200L, "In_Custody", 0L);

	@Test
	@DisplayName("0.24.0: the car and arrest kinds have their cooldowns, and the one-shot ones their priority, in the shipped cops.yml and with an old one")
	void carKinds_cooldownsAndPriority() throws IOException {
		RadioSettings old     = parse("Cops:\n   Radio:\n      Priority:\n         - \"Contact\"\n      Cooldown_Ticks:\n         Contact: 160\n"
		                              + TIERS, new ConfigReport()).getRadioSettings();
		RadioSettings shipped = parseBundled(new ConfigReport()).getRadioSettings();

		for (RadioSettings settings : List.of(old, shipped)) {
			CAR_COOLDOWN_TICKS.forEach((key, ticks) -> {
				assertEquals(ticks * 50L, settings.cooldownFor(key), key);
				assertEquals(List.of("Spikes_Hit", "Out_Of_Car", "In_Custody").contains(key), settings.isPriority(key), key);
			});
		}
		String yaml = resource("copsncrooks/cops.yml");
		CAR_COOLDOWN_TICKS.forEach((key, ticks) -> assertTrue(yaml.contains("\n         " + key + ": " + ticks), key));
		for (String key : List.of("Spikes_Hit", "Out_Of_Car", "In_Custody"))
			assertTrue(yaml.contains("\n         - \"" + key + "\""), key);
	}

	// ---------------------------------------------------------------------------------------------- bundled file

	@Test
	@DisplayName("the shipped cops.yml parses with an empty report to the spec numbers (= the record DEFAULTs), radio priority and cooldowns")
	void bundledCopsYml_hasDefaults() throws IOException {
		ConfigReport      report   = new ConfigReport();
		CopConfigProvider provider = parseBundled(report);

		assertEquals(new K9Settings(true, 2, 20.0, 1.35, 4.0, 24.0, 6.0, 60, 5, 40, 20, 32.0), provider.getK9Settings());
		assertEquals(K9Settings.DEFAULT, provider.getK9Settings());
		assertEquals(new ChopperSettings(true, 3, 5, 25.0, 12.0, 30.0, 48.0, 24.0, 100.0, 96.0, 30, 8,
		                                 List.of(new Part("GRAY_CONCRETE", 0, 0.0, 0.0, 0.0, false),
		                                         new Part("GRAY_CONCRETE", 0, 0.0, 0.2, -1.4, true),
		                                         new Part("IRON_TRAPDOOR", 0, 0.0, 0.9, 0.0, false)), null,
		                                 new ChopperSettings.Type("patrol", "police_chopper", 100.0, "Air One", 12.0, 25.0,
		                                                          12.0, 30.0, 24.0),
		                                 new ChopperSettings.Type("heavy", "heavy_chopper", 250.0, "Air Two", 9.0, 25.0,
		                                                          12.0, 30.0, 32.0)),
		             provider.getChopperSettings());
		assertEquals(new MountedSettings(true, 2, 1.6, 0.25, 120, 24.0), provider.getMountedSettings());
		assertEquals(MountedSettings.DEFAULT, provider.getMountedSettings());

		RadioSettings radio = provider.getRadioSettings();
		for (Map.Entry<String, Long> entry : COOLDOWN_TICKS.entrySet()) {
			assertEquals(entry.getValue() * 50L, radio.cooldownFor(entry.getKey()), "bundled " + entry.getKey());
		}
		for (String key : NEW_PRIORITY) {
			assertTrue(radio.isPriority(key), "bundled priority " + key);
		}
		assertTrue(report.issues().isEmpty(), () -> "bundled cops.yml has issues: " + report.issues());
	}

	@Test
	@DisplayName("the shipped cops.yml spells every K9, Chopper (3 Parts) and Mounted key, the 11 cooldowns and 4 priority kinds, each commented")
	void bundledCopsYml_hasTheThreeBlocks() throws IOException {
		String       yaml   = resource("copsncrooks/cops.yml");
		ConfigReport report = new ConfigReport();
		NodeReader root = NodeReader.of(new ConfigParser().parse(Path.of("cops.yml"), new StringReader(yaml), report)
		                                                  .root(), report);

		// exact key sets: a misspelt or missing key would silently fall back to the DEFAULT component
		assertEquals(Set.of("Enabled", "Min_Level", "Health", "Speed", "Bite_Damage", "Attack_Range", "Bark_Radius",
		                    "Scent_Seconds", "Check_Interval_Seconds", "Return_Seconds", "Overdue_Seconds", "Answer_Radius"),
		             keysOf(root, "Cops", "K9"));
		assertEquals(Set.of("Enabled", "Min_Level", "Second_Min_Level", "Above", "Orbit_Radius", "Orbit_Seconds",
		                    "Spawn_Distance", "Beam_Radius", "Health", "Gun_Range", "Search_Time_Bought",
		                    "Crash_Seconds", "Parts", "Type", "Second_Type", "Types"), keysOf(root, "Cops", "Chopper"));
		assertEquals(Set.of("patrol", "heavy", "scout"), keysOf(root, "Cops", "Chopper", "Types"));
		assertEquals(Set.of("Enabled", "Min_Level", "Speed", "Knock_Off_Chance", "Free_Horse_Seconds", "Remount_Radius"),
		             keysOf(root, "Cops", "Mounted"));

		MappingNode copsNode   = root.get("Cops").asMapping().orNull();
		MappingNode chopperNode = NodeReader.of(copsNode, report).get("Chopper").asMapping().orNull();
		List<MappingNode> parts = NodeReader.of(chopperNode, report).get("Parts").asList().ofMappings().orNull();
		assertEquals(3, parts.size(), "three default parts");
		for (MappingNode part : parts) {
			assertEquals(Set.of("Material", "Custom_Model_Data", "Right", "Up", "Forward", "Small"), part.entries().keySet());
		}

		// the 11 new kinds are spelt in the file itself (the code defaults would mask a missing entry)
		assertTrue(keysOf(root, "Cops", "Radio", "Cooldown_Ticks").containsAll(COOLDOWN_TICKS.keySet()),
		           "Cooldown_Ticks lacks one of " + COOLDOWN_TICKS.keySet());
		MappingNode radioNode = NodeReader.of(copsNode, report).get("Radio").asMapping().orNull();
		List<String> priority = NodeReader.of(radioNode, report).get("Priority").asList().ofStrings().orNull();
		assertTrue(priority.containsAll(NEW_PRIORITY), "Radio.Priority lacks one of " + NEW_PRIORITY + ": " + priority);

		// house style (Bundled020YamlTest precedent): a '# 0.23.0' line above the appended blocks, and a comment line
		// directly above EVERY key line after it, the Parts item lines ('- Material:') and their continuation keys
		// (Custom_Model_Data, Right, Up, Forward, Small) included
		List<String> lines = yaml.lines().toList();
		int from = -1;
		for (int i = 0; i < lines.size() && from < 0; i++) {
			if (lines.get(i).startsWith("   K9:")) from = i;
		}
		assertTrue(from > 0, "cops.yml has a K9 block");
		int marker = from - 1;
		while (marker >= 0 && lines.get(marker).strip().startsWith("#") && !lines.get(marker).strip().equals("# 0.23.0")) {
			marker--;
		}
		assertTrue(marker >= 0 && lines.get(marker).strip().equals("# 0.23.0"),
		           "a '# 0.23.0' line sits directly above the appended blocks");
		assertTrue(lines.stream().filter(line -> line.strip().equals("# 0.23.0")).count() >= 3,
		           "the Priority, Cooldown_Ticks and block appends each carry a '# 0.23.0' line");
		for (int i = marker + 1; i < lines.size(); i++) {
			String line = lines.get(i);
			if (!line.matches("\\s*(- )?[A-Z][A-Za-z0-9_]*:.*")) continue;
			assertTrue(lines.get(i - 1).strip().startsWith("#"), "no comment above: " + line.strip());
		}
		assertTrue(lines.stream().noneMatch(line -> !line.stripLeading().startsWith("#") && line.contains(": {")
		                                            && !line.contains("{}")), "cops.yml uses a flow-style map");
	}

	@Test
	@DisplayName("the shipped cops.yml spells Cops.Mounted.Remount_Radius: 24 as the last key of the Mounted block, a comment line directly above it (C-81)")
	void bundledCopsYml_remountRadiusKey() throws IOException {
		List<String> lines = resource("copsncrooks/cops.yml").lines().toList();
		int mounted = -1;
		int radius  = -1;
		for (int i = 0; i < lines.size(); i++) {
			if (lines.get(i).startsWith("   Mounted:")) mounted = i;
			if (radius < 0 && lines.get(i).strip().startsWith("Remount_Radius:")) radius = i;
		}
		assertTrue(mounted > 0, "cops.yml has a Mounted block");
		assertTrue(radius > mounted, "Remount_Radius sits inside the Mounted block");
		assertEquals("      Remount_Radius: 24", lines.get(radius).stripTrailing(), "block style, default 24");
		assertTrue(lines.get(radius - 1).strip().startsWith("#"), "a plain-English comment line directly above the key");
		assertTrue(lines.get(radius - 1).strip().length() > 12, "the comment says something");
		for (int i = mounted + 1; i < radius; i++) {
			assertTrue(lines.get(i).startsWith("      ") || lines.get(i).isBlank(), "still inside Mounted: " + lines.get(i));
		}
		for (int i = radius + 1; i < lines.size(); i++) {
			String line = lines.get(i);
			if (line.isBlank() || line.strip().startsWith("#")) continue;
			assertFalse(line.startsWith("      "), "no other Mounted key after Remount_Radius: " + line);
			break;
		}
	}

	// ------------------------------------------------------------------------------------------------- helpers

	private static Set<String> keysOf(NodeReader reader, String... path) {
		NodeReader current = reader;
		for (int i = 0; i < path.length - 1; i++) {
			MappingNode mapping = current.get(path[i]).asMapping().orNull();
			assertNotNull(mapping, "missing mapping " + path[i]);
			current = NodeReader.of(mapping, new ConfigReport());
		}
		MappingNode last = current.get(path[path.length - 1]).asMapping().orNull();
		assertNotNull(last, "missing mapping " + path[path.length - 1]);
		return last.entries().keySet();
	}

	private static CopConfigProvider parse(String yaml, ConfigReport report) {
		ConfigDocument document = new ConfigParser().parse(Path.of("cops.yml"), new StringReader(yaml), report);
		return new YamlCopConfigProvider(NodeReader.of(document.root(), report), report, null, null);
	}

	private static CopConfigProvider parseBundled(ConfigReport report) throws IOException {
		return parse(resource("copsncrooks/cops.yml"), report);
	}

	private static String resource(String name) throws IOException {
		try (InputStream in = Objects.requireNonNull(
				YamlCopConfigProviderHeavyUnitsTest.class.getClassLoader().getResourceAsStream(name), name)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}

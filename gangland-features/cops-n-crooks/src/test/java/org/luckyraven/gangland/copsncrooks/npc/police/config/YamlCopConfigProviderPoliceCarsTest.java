package org.luckyraven.gangland.copsncrooks.npc.police.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.luckyraven.keystone.persistence.config.ConfigDocument;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.23.1 lane C1: {@link YamlCopConfigProvider} reads {@code Cops.Police_Cars} into {@link PoliceCarSettings}. A missing
 * block or key is the default (police cars ON), an out-of-range value is clamped. Every expected number is the spec's,
 * written out here as a literal and never read from {@code PoliceCarSettings.DEFAULT}.
 */
@DisplayName("YamlCopConfigProvider - 0.23.1 Police_Cars block")
class YamlCopConfigProviderPoliceCarsTest {

	private static final String TIERS = """
			   Tiers:
			      1:
			         Display_Name: "&9Officer"
			         Health: 20.0
			         Damage: 2.0
			""";

	private static final PoliceCarSettings SPEC_DEFAULT =
			new PoliceCarSettings(true, 2, "sports_car", 2, 10.0, 24.0, 120);

	private static final List<String> KEYS = List.of("Enabled", "Min_Level", "Car_Type", "Max_Per_Chase", "Bail_Distance",
	                                                 "Remount_Radius", "Free_Car_Seconds");

	@Test
	@DisplayName("the record DEFAULT is (true, 2, sports_car, 2, 10.0, 24.0, 120)")
	void defaultRecord() {
		PoliceCarSettings d = PoliceCarSettings.DEFAULT;

		assertTrue(d.enabled());
		assertEquals(2, d.minLevel());
		assertEquals("sports_car", d.carType());
		assertEquals(2, d.maxPerChase());
		assertEquals(10.0, d.bailDistance());
		assertEquals(24.0, d.remountRadius());
		assertEquals(120, d.freeCarSeconds());
	}

	@Test
	@DisplayName("a provider that overrides nothing returns the spec default from getPoliceCarSettings()")
	void interfaceDefault() {
		// abstract methods stay unstubbed; the interface default method runs for real
		CopConfigProvider bare = Mockito.mock(CopConfigProvider.class, Mockito.CALLS_REAL_METHODS);
		PoliceCarSettings s = bare.getPoliceCarSettings();

		assertEquals(true, s.enabled());
		assertEquals(2, s.minLevel());
		assertEquals("sports_car", s.carType());
		assertEquals(2, s.maxPerChase());
		assertEquals(10.0, s.bailDistance());
		assertEquals(24.0, s.remountRadius());
		assertEquals(120, s.freeCarSeconds());
	}

	@Test
	@DisplayName("a cops.yml without Police_Cars (the 0.23.0 shipped file) gives the spec default: cars ON")
	void missingBlock_default() {
		CopConfigProvider provider = parse("Cops:\n   Mounted:\n      Min_Level: 3\n" + TIERS, new ConfigReport());

		assertEquals(SPEC_DEFAULT, provider.getPoliceCarSettings());
	}

	@Test
	@DisplayName("a block with one key: the other six are the spec defaults")
	void partialBlock_missingKeysDefault() {
		CopConfigProvider provider = parse("Cops:\n   Police_Cars:\n      Min_Level: 4\n" + TIERS, new ConfigReport());

		assertEquals(new PoliceCarSettings(true, 4, "sports_car", 2, 10.0, 24.0, 120), provider.getPoliceCarSettings());
	}

	@Test
	@DisplayName("Cops.Police_Cars: every key is read, with an empty report")
	void parsesEveryKey() {
		ConfigReport report = new ConfigReport();
		CopConfigProvider provider = parse("""
				Cops:
				   Police_Cars:
				      Enabled: false
				      Min_Level: 3
				      Car_Type: pickup_truck
				      Max_Per_Chase: 1
				      Bail_Distance: 12
				      Remount_Radius: 30
				      Free_Car_Seconds: 60
				""" + TIERS, report);

		assertEquals(new PoliceCarSettings(false, 3, "pickup_truck", 1, 12.0, 30.0, 60), provider.getPoliceCarSettings());
		assertTrue(report.issues().isEmpty(), () -> "unexpected issues: " + report.issues());
	}

	@Test
	@DisplayName("out-of-range values clamp to the range edge, never to the default")
	void clamps() {
		PoliceCarSettings low = parse("""
				Cops:
				   Police_Cars:
				      Min_Level: 0
				      Max_Per_Chase: -1
				      Bail_Distance: 1
				      Remount_Radius: -5
				      Free_Car_Seconds: 3
				""" + TIERS, new ConfigReport()).getPoliceCarSettings();
		assertEquals(1, low.minLevel());
		assertEquals(0, low.maxPerChase());
		assertEquals(4.0, low.bailDistance());
		assertEquals(0.0, low.remountRadius());
		assertEquals(10, low.freeCarSeconds());

		PoliceCarSettings high = parse("""
				Cops:
				   Police_Cars:
				      Min_Level: 9
				      Max_Per_Chase: 10
				      Bail_Distance: 50
				      Remount_Radius: 100
				""" + TIERS, new ConfigReport()).getPoliceCarSettings();
		assertEquals(5, high.minLevel());
		assertEquals(6, high.maxPerChase());
		assertEquals(32.0, high.bailDistance());
		assertEquals(64.0, high.remountRadius());
	}

	@Test
	@DisplayName("blank or missing Car_Type is sports_car; an unknown id is kept as written (the gadget owns the list)")
	void blankCarType_default() {
		assertEquals("sports_car", carType("      Car_Type: ''\n"));
		assertEquals("sports_car", carType("      Car_Type: \"\"\n"));
		assertEquals("sports_car", carType("      Enabled: true\n"));
		assertEquals("nope", carType("      Car_Type: nope\n"));
	}

	@Test
	@DisplayName("the bundled copsncrooks/cops.yml sends police_cruiser, keeps the spec default otherwise, and ships all seven keys, each with a comment")
	void bundledCopsYml_hasBlock() throws IOException {
		String yaml = resource("copsncrooks/cops.yml");
		ConfigReport report = new ConfigReport();

		assertEquals(new PoliceCarSettings(true, 2, "police_cruiser", 2, 10.0, 24.0, 120),
		             parse(yaml, report).getPoliceCarSettings());

		List<String> lines = yaml.lines().toList();
		int header = -1;
		for (int i = 0; i < lines.size(); i++) {
			if (lines.get(i).strip().equals("Police_Cars:")) {
				header = i;
			}
		}
		assertTrue(header >= 0, "cops.yml has no Police_Cars block");
		for (String key : KEYS) {
			int at = -1;
			for (int i = header + 1; i < lines.size() && at < 0; i++) {
				if (lines.get(i).strip().startsWith(key + ":")) {
					at = i;
				}
			}
			assertTrue(at > 0, "Police_Cars is missing key " + key);
			assertTrue(lines.get(at - 1).strip().startsWith("#"), "no comment line above " + key);
		}
	}

	@Test
	@DisplayName("the bundled cops.yml still parses the Mounted block to its 0.23.0 values")
	void otherBlocksUnchanged() throws IOException {
		String yaml = resource("copsncrooks/cops.yml");
		CopConfigProvider provider = parse(yaml, new ConfigReport());

		assertEquals(new MountedSettings(true, 2, 1.6, 0.25, 120, 24.0), provider.getMountedSettings());
		assertTrue(yaml.contains("Police_Cars:"), "the Police_Cars block ships after Mounted");
		assertTrue(yaml.indexOf("Police_Cars:") > yaml.indexOf("Mounted:"), "Police_Cars comes after Mounted");
	}

	// ------------------------------------------------------------------------------------------------------ helpers

	private static String carType(String lines) {
		return parse("Cops:\n   Police_Cars:\n" + lines + TIERS, new ConfigReport()).getPoliceCarSettings().carType();
	}

	private static CopConfigProvider parse(String yaml, ConfigReport report) {
		ConfigDocument document = new ConfigParser().parse(Path.of("cops.yml"), new StringReader(yaml), report);
		return new YamlCopConfigProvider(NodeReader.of(document.root(), report), report, null, null);
	}

	private static String resource(String name) throws IOException {
		try (InputStream in = Objects.requireNonNull(
				YamlCopConfigProviderPoliceCarsTest.class.getClassLoader().getResourceAsStream(name), name)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}

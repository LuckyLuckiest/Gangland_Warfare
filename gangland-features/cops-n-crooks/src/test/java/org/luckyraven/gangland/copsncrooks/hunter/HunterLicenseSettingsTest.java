package org.luckyraven.gangland.copsncrooks.hunter;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.persistence.config.ConfigReport;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.22.0 licence lane: {@code Hunters.License} of {@code hunters.yml}. The in-code default equals the shipped file, every
 * key is read, a missing or invalid key is the default (never a zero price or a zero-second timer).
 */
@DisplayName("HunterSettings.License (hunters.yml Hunters.License)")
class HunterLicenseSettingsTest {

	private static final HunterSettings.License SHIPPED = new HunterSettings.License(true, 5000, 7, 1800, 30, 5, 3,
	                                                                                  0.25, 2500);

	private static String shippedYaml() throws IOException {
		try (InputStream in = HunterLicenseSettingsTest.class.getClassLoader()
		                                                     .getResourceAsStream("copsncrooks/hunters.yml")) {
			assertNotNull(in, "copsncrooks/hunters.yml is not in the module jar");
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static HunterSettings.License parseLicense(String yaml) {
		return HunterSettings.parse(HunterSettingsTest.read(yaml)).license();
	}

	@Test
	@DisplayName("License.DEFAULT is the shipped block: on, 5000, 7 days, 1800 s, 30 min, 5 s, 3 s, 25%, cap 2500")
	void defaultEqualsShipped() {
		assertEquals(SHIPPED, HunterSettings.License.DEFAULT);
		assertEquals(SHIPPED, HunterSettings.DEFAULT.license());
	}

	@Test
	@DisplayName("the seven-argument constructor (the pre-licence callers) carries the default licence block")
	void oldConstructorCarriesDefaultLicense() {
		assertEquals(HunterSettings.License.DEFAULT, HunterSettingsTest.SHIPPED.license());
	}

	@Test
	@DisplayName("the shipped hunters.yml has a commented Hunters.License block with all nine keys, and it parses to the default")
	void shippedFileCarriesEveryKey() throws IOException {
		String       yaml  = shippedYaml();
		ConfigReport report = new ConfigReport();
		HunterSettings parsed = HunterSettings.parse(HunterSettingsTest.read(yaml, report));

		assertTrue(report.isEmpty(), () -> "issues: " + report.issues());
		assertEquals(SHIPPED, parsed.license());

		List<String> lines = yaml.lines().map(String::strip).toList();
		int block = lines.indexOf("License:");
		assertTrue(block > 0, "no License: block in the shipped file");
		assertTrue(lines.get(block - 1).startsWith("#"), "the License block carries a comment");
		for (String expected : List.of("Enabled: true", "Price: 5000", "Days: 7", "Contract_Cooldown_Seconds: 1800",
		                               "Contract_Minutes: 30", "Compass_Update_Seconds: 5", "Capture_Hold_Seconds: 3", "Capture_Window_Seconds: 15",
		                               "Fine_Share: 0.25", "Fine_Share_Cap: 2500")) {
			int at = lines.subList(block, lines.size()).indexOf(expected);
			assertTrue(at > 0, "the shipped file lacks '" + expected + "' under License");
			assertTrue(lines.get(block + at - 1).startsWith("#"), "'" + expected + "' needs its comment line above");
		}
	}

	@Test
	@DisplayName("a file with no License block, or one that is not a mapping, is the default licence")
	void missingBlockIsDefault() {
		assertEquals(SHIPPED, parseLicense("Hunters:\n   Cooldown_Seconds: 30\n"));
		assertEquals(SHIPPED, parseLicense("Hunters:\n   License: 5\n"));
		assertEquals(SHIPPED, HunterSettings.License.parse(null));
	}

	@Test
	@DisplayName("a partial block keeps the default for every missing key")
	void partialBlockKeepsDefaults() {
		HunterSettings.License parsed = parseLicense("Hunters:\n   License:\n      Price: 250\n");

		assertEquals(new HunterSettings.License(true, 250, 7, 1800, 30, 5, 3, 0.25, 2500), parsed);
	}

	@Test
	@DisplayName("every key is read")
	void everyKeyIsRead() {
		String yaml = """
		              Hunters:
		                 License:
		                    Enabled: false
		                    Price: 120.5
		                    Days: 3
		                    Contract_Cooldown_Seconds: 60
		                    Contract_Minutes: 10
		                    Compass_Update_Seconds: 2
		                    Capture_Hold_Seconds: 0
		                    Fine_Share: 0.5
		                    Fine_Share_Cap: 99
		              """;
		ConfigReport report = new ConfigReport();

		HunterSettings.License parsed = HunterSettings.parse(HunterSettingsTest.read(yaml, report)).license();

		assertTrue(report.isEmpty(), () -> "issues: " + report.issues());
		assertEquals(new HunterSettings.License(false, 120.5, 3, 60, 10, 2, 0, 0.5, 99), parsed);
	}

	@Test
	@DisplayName("invalid values are the default: a negative price or cap, a zero-day licence, a zero-minute contract or timer, a share above 1")
	void invalidValuesFallBack() {
		String yaml = """
		              Hunters:
		                 License:
		                    Price: -5
		                    Days: 0
		                    Contract_Cooldown_Seconds: -1
		                    Contract_Minutes: 0
		                    Compass_Update_Seconds: 0
		                    Capture_Hold_Seconds: -2
		                    Fine_Share: 1.5
		                    Fine_Share_Cap: -10
		              """;

		assertEquals(SHIPPED, parseLicense(yaml));
		assertEquals(SHIPPED.fineShare(), parseLicense("Hunters:\n   License:\n      Fine_Share: -0.1\n").fineShare());
	}

	@Test
	@DisplayName("C-72: Capture_Window_Seconds defaults to 15, is read, and a value below 1 is the default")
	void captureWindowSeconds() {
		assertEquals(15, SHIPPED.captureWindowSeconds());
		assertEquals(40, parseLicense("Hunters:\n   License:\n      Capture_Window_Seconds: 40\n").captureWindowSeconds());
		assertEquals(15, parseLicense("Hunters:\n   License:\n      Capture_Window_Seconds: 0\n").captureWindowSeconds());
	}
}

package org.luckyraven.gangland.copsncrooks.wanted.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.MappingNode;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 0.23.0 lane wanted (P-CH-5, P-CH-9, D-23-10, D-23-11): Horse_Theft and Chopper_Down are priced, never witness-gated. */
@DisplayName("ChaseConfig - 0.23.0 Horse_Theft and Chopper_Down")
class ChaseConfigHeavyUnitsTest {

	private static final String OLD_FILE = "Wanted:\n   Heat:\n      Crimes:\n         Car_Theft: 60\n         Kill_Cop: 150\n";

	private static NodeReader wanted(String yaml, ConfigReport report) {
		NodeReader  file    = NodeReader.of(new ConfigParser().parse(Path.of("wanted.yml"), new StringReader(yaml), report)
		                                                      .root(), report);
		MappingNode section = file.get("Wanted").asMapping().orNull();
		return section == null ? null : NodeReader.of(section, report);
	}

	private static String shippedText() throws IOException {
		try (InputStream in = ChaseConfigHeavyUnitsTest.class.getClassLoader()
		                                                     .getResourceAsStream("copsncrooks/wanted.yml")) {
			assertNotNull(in, "copsncrooks/wanted.yml must ship in the module jar");
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	@Test
	@DisplayName("the code default prices Horse_Theft 60 and Chopper_Down 250")
	void codeDefault_pricesNewCrimes() {
		assertEquals(60, HeatSettings.DEFAULT.weightOf("Horse_Theft"));
		assertEquals(250, HeatSettings.DEFAULT.weightOf("Chopper_Down"));
		assertEquals(250, ChaseConfig.DEFAULT.heat().weightOf("Chopper_Down"));
	}

	@Test
	@DisplayName("an old wanted.yml without the two keys still prices them through the code defaults")
	void oldWantedYml_pricesNewCrimes() {
		ConfigReport report = new ConfigReport();

		HeatSettings heat = ChaseConfig.parse(wanted(OLD_FILE, report), report).heat();

		assertEquals(250, heat.weightOf("Chopper_Down"));
		assertEquals(60, heat.weightOf("Horse_Theft"));
		assertEquals(60, heat.weightOf("Car_Theft"));
	}

	@Test
	@DisplayName("a server that sets the weights in wanted.yml wins over the defaults")
	void ownerOverride_wins() {
		ConfigReport report = new ConfigReport();

		HeatSettings heat = ChaseConfig.parse(wanted(
				"Wanted:\n   Heat:\n      Crimes:\n         Chopper_Down: 300\n         Horse_Theft: 0\n", report),
		                                      report).heat();

		assertEquals(300, heat.weightOf("Chopper_Down"));
		assertEquals(0, heat.weightOf("Horse_Theft"));
	}

	@Test
	@DisplayName("the shipped wanted.yml lists both weights under Wanted.Heat.Crimes and parses to the default, no issues")
	void bundledWantedYml_matchesDefaults() throws IOException {
		String            yaml   = shippedText();
		YamlConfiguration file   = YamlConfiguration.loadConfiguration(new StringReader(yaml));
		ConfigReport      report = new ConfigReport();

		ChaseConfig parsed = ChaseConfig.parse(wanted(yaml, report), report);

		assertEquals(60, file.getInt("Wanted.Heat.Crimes.Horse_Theft", -1), "Horse_Theft must be in the shipped file");
		assertEquals(250, file.getInt("Wanted.Heat.Crimes.Chopper_Down", -1), "Chopper_Down must be in the shipped file");
		assertEquals(60, parsed.heat().weightOf("Horse_Theft"));
		assertEquals(250, parsed.heat().weightOf("Chopper_Down"));
		assertEquals(ChaseConfig.DEFAULT, parsed);
		assertTrue(report.isEmpty(), report.issues().toString());
	}

	@Test
	@DisplayName("GUARD D-23-11: neither new crime is in the shipped Witnesses.Crimes or the WitnessSettings default")
	void newCrimes_notWitnessGated() throws IOException {
		YamlConfiguration file = YamlConfiguration.loadConfiguration(new StringReader(shippedText()));

		assertFalse(file.getStringList("Wanted.Witnesses.Crimes").contains("Chopper_Down"));
		assertFalse(file.getStringList("Wanted.Witnesses.Crimes").contains("Horse_Theft"));
		assertFalse(WitnessSettings.DEFAULT.crimes().contains("Chopper_Down"));
		assertFalse(WitnessSettings.DEFAULT.crimes().contains("Horse_Theft"));
	}
}

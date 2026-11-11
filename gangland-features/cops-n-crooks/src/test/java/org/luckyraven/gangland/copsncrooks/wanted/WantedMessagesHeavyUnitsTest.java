package org.luckyraven.gangland.copsncrooks.wanted;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.wanted.hud.HudFixtures;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 0.23.0 lane wanted (P-CH-3, P-CH-5, P-CH-9): the four new lines in both bundles and their in-code fallbacks. */
@DisplayName("WantedMessages - the 0.23.0 heavy-units keys")
class WantedMessagesHeavyUnitsTest {

	/** name, path, shipped English text (= fallback) */
	private static final String[][] NEW_KEYS = {
			{"REPORT_CHOPPERS_DOWN", "Pursuit_Report.Choppers_Down", "&7Choppers downed: &f%count%"},
			{"HUD_CHOPPER_OVERHEAD", "Hud.Chopper_Overhead", "&e⚠ Chopper overhead. Get under a roof."},
	};

	private static final String[] CRIME_PATHS = {"Crimes.Horse_Theft", "Crimes.Chopper_Down"};

	@TempDir
	Path tempDir;

	@BeforeAll
	static void prime() throws ReflectiveOperationException {
		HudFixtures.primeMoneySymbol();
	}

	private static YamlConfiguration load(String resource) throws IOException {
		try (InputStream in = WantedMessagesHeavyUnitsTest.class.getClassLoader().getResourceAsStream(resource)) {
			assertNotNull(in, resource + " must ship in the module jar");
			return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
	}

	private static WantedMessages.Key key(String name) {
		return Arrays.stream(WantedMessages.Key.values()).filter(k -> k.name().equals(name)).findFirst()
		             .orElseThrow(() -> new AssertionError("WantedMessages.Key." + name + " is missing"));
	}

	private static String plain(String line) {
		return line.replaceAll("§.", "");
	}

	@Test
	@DisplayName("the two Key constants exist with the agreed path and fallback text")
	void keys_existWithPathAndFallback() {
		for (String[] row : NEW_KEYS) {
			assertEquals(row[1], key(row[0]).path, row[0]);
			assertEquals(row[2], key(row[0]).fallback, row[0]);
		}
	}

	@Test
	@DisplayName("the English bundle carries all four lines; the two Key lines equal the fallback")
	void bundles_haveNewKeys_english() throws IOException {
		YamlConfiguration yaml = load("copsncrooks/wanted_messages.yml");

		for (String[] row : NEW_KEYS) {
			assertEquals(row[2], yaml.getString(row[1]), row[1]);
		}
		assertEquals("Horse theft", yaml.getString("Crimes.Horse_Theft"));
		assertEquals("Shooting down a police chopper", yaml.getString("Crimes.Chopper_Down"));
	}

	@Test
	@DisplayName("the Spanish bundle has the same four paths; the warning sign survives the UTF-8 round trip")
	void bundles_haveNewKeys_spanish() throws IOException {
		YamlConfiguration es = load("copsncrooks/wanted_messages_es.yml");

		for (String[] row : NEW_KEYS) {
			assertTrue(es.isString(row[1]), row[1] + " is missing from wanted_messages_es.yml");
		}
		for (String path : CRIME_PATHS) {
			assertTrue(es.isString(path), path + " is missing from wanted_messages_es.yml");
		}
		assertTrue(es.getString("Hud.Chopper_Overhead", "").contains("⚠"), "the warning sign was lost");
		assertTrue(es.getString("Pursuit_Report.Choppers_Down", "").contains("%count%"));
		assertTrue(load("copsncrooks/wanted_messages.yml").getString("Hud.Chopper_Overhead", "").contains("⚠"));
	}

	@Test
	@DisplayName("a file that lacks the keys answers the code defaults: crime labels, report line and warning text")
	void oldFile_fallsBackToCodeDefaults() throws IOException {
		WantedMessages messages = HudFixtures.messages(tempDir);

		assertEquals("Horse theft", messages.crimeName("Horse_Theft"));
		assertEquals("Shooting down a police chopper", messages.crimeName("Chopper_Down"));
		assertTrue(plain(messages.format(key("REPORT_CHOPPERS_DOWN"), Map.of("count", "2")))
				           .contains("Choppers downed: 2"));
		assertTrue(plain(messages.format(key("HUD_CHOPPER_OVERHEAD"), Map.of()))
				           .contains("Chopper overhead. Get under a roof."));
	}

	@Test
	@DisplayName("both bundles parse with an empty ConfigReport and no top-level block appears twice (no shadowed Hud/Crimes/Pursuit_Report)")
	void bundles_parseClean_noShadowedBlocks() throws IOException {
		for (String resource : new String[]{"copsncrooks/wanted_messages.yml", "copsncrooks/wanted_messages_es.yml"}) {
			String text;
			try (InputStream in = WantedMessagesHeavyUnitsTest.class.getClassLoader().getResourceAsStream(resource)) {
				assertNotNull(in, resource + " must ship in the module jar");
				text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			}
			ConfigReport report = new ConfigReport();
			new ConfigParser().parse(Path.of(resource), new StringReader(text), report);
			assertTrue(report.issues().isEmpty(), () -> resource + " issues: " + report.issues());

			List<String> tops = new ArrayList<>();
			for (String line : text.split("\\R")) {
				if (line.matches("^[A-Za-z_]+:.*")) {
					tops.add(line.substring(0, line.indexOf(':')));
				}
			}
			Set<String> seen = new HashSet<>();
			for (String top : tops) {
				assertTrue(seen.add(top), resource + ": top-level block '" + top + "' appears twice");
			}
		}

		YamlConfiguration en = load("copsncrooks/wanted_messages.yml");
		assertTrue(en.isString("Hud.No_Cop_Search"), "Hud.No_Cop_Search was shadowed");
		assertTrue(en.isString("Pursuit_Report.Cops_Down"), "Pursuit_Report.Cops_Down was shadowed");
		assertTrue(en.isString("Crimes.Kill_Cop"), "Crimes.Kill_Cop was shadowed");
	}
}

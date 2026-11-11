package org.luckyraven.gangland.copsncrooks.wanted;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.wanted.hud.HudFixtures;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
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
}

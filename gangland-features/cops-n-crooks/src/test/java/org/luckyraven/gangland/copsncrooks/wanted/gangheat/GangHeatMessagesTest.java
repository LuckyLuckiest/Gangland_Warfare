package org.luckyraven.gangland.copsncrooks.wanted.gangheat;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.GangHeatMessages.Key;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.testkit.PluginMocks;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link GangHeatMessages} (0.22.0): the five gang chat lines, shipped in English and Spanish with the same text as the
 * in-code fallback, {@code %turf%} replaced.
 */
@DisplayName("GangHeatMessages - gang_heat_messages(_es).yml")
class GangHeatMessagesTest {

	@TempDir
	Path tempDir;

	private static YamlConfiguration load(String resource) throws IOException {
		try (InputStream in = GangHeatMessagesTest.class.getResourceAsStream(resource)) {
			assertNotNull(in, resource + " is not on the classpath");
			return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
	}

	private GangHeatMessages build(String yaml) throws IOException {
		JavaPlugin  plugin  = PluginMocks.plugin(tempDir);
		FileManager manager = new FileManager(plugin);
		Path        file    = tempDir.resolve("gang_heat_messages.yml");
		Files.writeString(file, yaml, StandardCharsets.UTF_8);
		manager.addFile(new FileHandler(plugin, file.toFile()), false);
		return new GangHeatMessages(manager);
	}

	@Test
	@DisplayName("every key is shipped in the English file with the same non-empty text as its fallback, naming %turf%")
	void englishFileMatchesFallbacks() throws IOException {
		YamlConfiguration yaml = load("/copsncrooks/gang_heat_messages.yml");

		for (Key key : Key.values()) {
			assertTrue(yaml.isString(key.path), key.path + " is missing from gang_heat_messages.yml");
			assertFalse(key.fallback.isBlank(), key.path + " has no in-code fallback");
			assertEquals(key.fallback, yaml.getString(key.path), key.path);
			assertTrue(key.fallback.contains("%turf%"), key.path + " does not name the turf");
		}
	}

	@Test
	@DisplayName("the Spanish file carries every key, each naming %turf% and differing from the English text")
	void spanishFileHasEveryKey() throws IOException {
		YamlConfiguration spanish = load("/copsncrooks/gang_heat_messages_es.yml");
		YamlConfiguration english = load("/copsncrooks/gang_heat_messages.yml");

		for (Key key : Key.values()) {
			assertTrue(spanish.isString(key.path), key.path + " is missing from gang_heat_messages_es.yml");
			assertTrue(spanish.getString(key.path).contains("%turf%"), key.path + " (es) does not name the turf");
			assertTrue(!spanish.getString(key.path).equals(english.getString(key.path)), key.path + " (es) is not translated");
		}
	}

	@Test
	@DisplayName("format replaces %turf% with the turf name, from the shipped file")
	void formatReplacesTheTurf() throws IOException {
		GangHeatMessages messages = build(new String(Objects.requireNonNull(
				getClass().getResourceAsStream("/copsncrooks/gang_heat_messages.yml")).readAllBytes(), StandardCharsets.UTF_8));

		for (Key key : Key.values()) {
			String line = messages.format(key, Map.of("turf", "Eastside"));

			assertTrue(line.contains("Eastside"), key.path + ": " + line);
			assertFalse(line.contains("%turf%"), key.path + ": " + line);
		}
	}

	@Test
	@DisplayName("the file's text wins over the fallback and its & codes are coloured, with %turf% replaced")
	void fileTextWinsAndIsColoured() throws IOException {
		GangHeatMessages messages = build("Raid_Start: '&cCustom raid on %turf%'\n");

		String line = messages.format(Key.RAID_START, Map.of("turf", "Docks"));

		assertTrue(line.contains("§cCustom raid on Docks"), line);
		assertFalse(line.contains("&c"), line);
	}

	@Test
	@DisplayName("a key the file lacks falls back to the in-code text, still with the turf replaced")
	void missingKeyFallsBack() throws IOException {
		GangHeatMessages messages = build("Other: 1\n");

		String line = messages.format(Key.RAID_START, Map.of("turf", "Docks"));

		assertTrue(line.contains("Docks"), line);
		assertFalse(line.contains("%turf%"), line);
	}
}

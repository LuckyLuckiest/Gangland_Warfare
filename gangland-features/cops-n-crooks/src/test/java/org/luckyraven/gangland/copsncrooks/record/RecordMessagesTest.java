package org.luckyraven.gangland.copsncrooks.record;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.testkit.PluginMocks;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link RecordMessages.Key}: every key is shipped in {@code record_messages.yml} with the same text as its in-code
 * fallback, carries its placeholders, and the Spanish file translates it.
 */
@DisplayName("RecordMessages - bundled English and Spanish text")
class RecordMessagesTest {

	private static final Map<RecordMessages.Key, List<String>> PLACEHOLDERS = Map.ofEntries(
			Map.entry(RecordMessages.Key.SHEET_HEADER, List.of("%player%")),
			Map.entry(RecordMessages.Key.SHEET_ROW, List.of("%district%", "%crimes%", "%heat%", "%bounty%")),
			Map.entry(RecordMessages.Key.SHEET_EMPTY, List.of("%player%")),
			Map.entry(RecordMessages.Key.SHEET_RECOGNIZED, List.of("%district%")),
			Map.entry(RecordMessages.Key.SHEET_DEAD_OR_ALIVE, List.of("%district%", "%bounty%")),
			Map.entry(RecordMessages.Key.SHEET_PAY_AT, List.of("%station%")),
			Map.entry(RecordMessages.Key.PAY_DONE, List.of("%district%", "%amount%")),
			Map.entry(RecordMessages.Key.PAY_INSUFFICIENT, List.of("%district%", "%amount%")),
			Map.entry(RecordMessages.Key.PAY_NOT_AT_STATION, List.of("%radius%")),
			Map.entry(RecordMessages.Key.PAY_NOTHING, List.of()),
			Map.entry(RecordMessages.Key.PAY_ECONOMY_ERROR, List.of()),
			Map.entry(RecordMessages.Key.RECOGNIZED_TITLE, List.of("%district%")),
			Map.entry(RecordMessages.Key.DEAD_OR_ALIVE_MESSAGE, List.of("%district%")),
			Map.entry(RecordMessages.Key.PLAYER_NOT_FOUND, List.of("%player%")),
			Map.entry(RecordMessages.Key.NO_PERMISSION_OTHERS, List.of()),
			Map.entry(RecordMessages.Key.NEEDS_PLAYER, List.of()));

	@TempDir
	Path tempDir;

	/** Colouring a line reads {@code Settings.moneySymbol}, which only a loaded settings.yml sets. */
	@BeforeAll
	static void primeMoneySymbol() throws ReflectiveOperationException {
		Field field = Settings.class.getDeclaredField("moneySymbol");
		field.setAccessible(true);
		if (field.get(null) == null) {
			field.set(null, "$");
		}
	}

	private RecordMessages messages(String yaml) throws IOException {
		Files.writeString(tempDir.resolve("record_messages.yml"), yaml, StandardCharsets.UTF_8);
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		fileManager.addFile(new FileHandler(plugin, tempDir.resolve("record_messages.yml").toFile()), false);
		return new RecordMessages(fileManager);
	}

	@Test
	@DisplayName("format replaces every %name% from the file, and falls back to the in-code text when the key is missing")
	void format_replacesPlaceholders_fallsBackWhenMissing() throws IOException {
		RecordMessages messages = messages("Sheet:\n   Header: \"&7Rap sheet &f%player%\"\n");

		String header = messages.format(RecordMessages.Key.SHEET_HEADER, Map.of("player", "Steve"));
		String paid   = messages.format(RecordMessages.Key.PAY_DONE, Map.of("district", "Market", "amount", "5,000"));

		assertTrue(header.contains("Rap sheet") && header.contains("Steve") && !header.contains("%"), header);
		assertTrue(paid.contains("Market") && paid.contains("5,000") && !paid.contains("%"), paid);
	}

	@Test
	@DisplayName("the placeholder table covers every key (a new key must be added to it)")
	void tableCoversEveryKey() {
		assertEquals(RecordMessages.Key.values().length, PLACEHOLDERS.size());
	}

	@Test
	@DisplayName("each key is shipped in record_messages.yml with its fallback, non-blank, with its placeholders")
	void everyKeyIsShippedWithItsFallback() throws IOException {
		YamlConfiguration en = load("/copsncrooks/record_messages.yml");

		for (RecordMessages.Key key : RecordMessages.Key.values()) {
			assertTrue(en.isString(key.path), key.path + " is missing from record_messages.yml");
			assertFalse(key.fallback.isBlank(), key.path + " has a blank fallback");
			assertEquals(key.fallback, en.getString(key.path), key.path);
			for (String placeholder : PLACEHOLDERS.get(key)) {
				assertTrue(key.fallback.contains(placeholder), key.path + " lacks " + placeholder);
			}
		}
	}

	@Test
	@DisplayName("each key is translated in record_messages_es.yml: present, differs from English, same placeholders")
	void spanishTranslatesEveryKey() throws IOException {
		YamlConfiguration en = load("/copsncrooks/record_messages.yml");
		YamlConfiguration es = load("/copsncrooks/record_messages_es.yml");

		for (RecordMessages.Key key : RecordMessages.Key.values()) {
			assertTrue(es.isString(key.path), key.path + " is missing from record_messages_es.yml");
			assertNotEquals(en.getString(key.path), es.getString(key.path), key.path + " is not translated");
			for (String placeholder : PLACEHOLDERS.get(key)) {
				assertTrue(es.getString(key.path).contains(placeholder), "es " + key.path + " lacks " + placeholder);
			}
		}
	}

	private static YamlConfiguration load(String resource) throws IOException {
		try (InputStream in = RecordMessagesTest.class.getResourceAsStream(resource)) {
			assertNotNull(in, resource + " is not on the classpath");
			return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
	}
}

package org.luckyraven.gangland.copsncrooks.detainment.transport;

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
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * 0.22.0 lane transport: {@link TransportMessages#format} substitutes every {@code %name%} and the colour codes, reads
 * the file line when there is one and the in-code fallback when there is not (the {@code WantedMessagesTest} pattern).
 */
@DisplayName("TransportMessages - format")
class TransportMessagesFormatTest {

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

	private TransportMessages messages(String yaml) throws IOException {
		Files.writeString(tempDir.resolve("transport_messages.yml"), yaml, StandardCharsets.UTF_8);
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		fileManager.addFile(new FileHandler(plugin, tempDir.resolve("transport_messages.yml").toFile()), false);
		return new TransportMessages(fileManager);
	}

	@Test
	@DisplayName("a line in the file has every %name% replaced and its colour codes applied")
	void fileLine_placeholdersAndColours() throws IOException {
		TransportMessages messages = messages("Alert: \"&c%player% to %station% at %x% / %z%\"\n");

		assertEquals("§cSteve to Northside Station at 120 / -40",
		             messages.format(TransportFixture.key("ALERT"),
		                             Map.of("player", "Steve", "station", "Northside Station", "x", "120", "z", "-40")));
	}

	@Test
	@DisplayName("a file that lacks the key reads the in-code fallback, placeholders filled")
	void missingKey_fallsBackInCode() throws IOException {
		TransportMessages messages = messages("Rescued: \"&aFree\"\n");

		assertEquals("§cYou have arrived at §fNorthside Station§c.",
		             messages.format(TransportFixture.key("ARRIVED"), Map.of("station", "Northside Station")));
	}

	@Test
	@DisplayName("a placeholder the caller does not give is left as written, and a repeated one is replaced everywhere")
	void unknownAndRepeatedPlaceholders() throws IOException {
		TransportMessages messages = messages("Prisoner_Title: \"%station% and %station% then %other%\"\n");

		assertEquals("Northside and Northside then %other%",
		             messages.format(TransportFixture.key("PRISONER_TITLE"), Map.of("station", "Northside")));
	}

	@Test
	@DisplayName("the shipped file, with all four alert values given, leaves no %placeholder% behind")
	void shippedAlert_fullySubstituted() throws IOException {
		String shipped = Files.readString(Path.of("src/main/resources/copsncrooks/transport_messages.yml"),
		                                  StandardCharsets.UTF_8);

		String line = messages(shipped).format(TransportFixture.key("ALERT"),
		                                       Map.of("player", "Steve", "station", "Northside Station", "x", "120",
		                                              "z", "-40"));

		assertFalse(line.contains("%"), line);
		assertEquals("§cSteve §7is being taken to §fNorthside Station §7- near §f120, -40", line);
	}
}

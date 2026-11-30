package org.luckyraven.gangland.copsncrooks.jail;

import org.bukkit.ChatColor;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code JailMessages.format}: the file's line with its {@code %placeholders%} filled, or the in-code fallback. */
@DisplayName("JailMessages - format and fallback")
class JailMessagesTest {

	@TempDir
	Path tempDir;

	/** Colouring a line reads {@code Settings.moneySymbol}, which only a loaded settings.yml sets. */
	@BeforeAll
	static void primeMoneySymbol() throws ReflectiveOperationException {
		Field field = Settings.class.getDeclaredField("moneySymbol");
		field.setAccessible(true);
		if (field.get(null) == null) field.set(null, "$");
	}

	private JailMessages messages(String yaml) throws IOException {
		Path file = tempDir.resolve("jail_messages.yml");
		Files.writeString(file, yaml, StandardCharsets.UTF_8);
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		fileManager.addFile(new FileHandler(plugin, file.toFile()), false);
		return new JailMessages(fileManager);
	}

	@Test
	@DisplayName("a line from the file gets every %placeholder% replaced and its colour codes translated")
	void formatFillsPlaceholders() throws IOException {
		JailMessages messages = messages("""
				Jail:
				   Quarry_Credit: "&a-%seconds%s, %remaining%s left"
				""");

		String line = messages.format(JailMessages.Key.QUARRY_CREDIT, Map.of("seconds", "5", "remaining", "295"));

		assertEquals("-5s, 295s left", ChatColor.stripColor(line));
		assertFalse(line.contains("&a"), "the & code is translated");
	}

	@Test
	@DisplayName("a file that lacks the key reads the in-code fallback, which is not empty")
	void missingKeyUsesTheFallback() throws IOException {
		JailMessages messages = messages("Jail:\n");

		String line = messages.format(JailMessages.Key.INFO_NO_VOLUMES, Map.of());

		assertFalse(JailMessages.Key.INFO_NO_VOLUMES.fallback.isBlank());
		assertEquals(ChatColor.translateAlternateColorCodes('&', JailMessages.Key.INFO_NO_VOLUMES.fallback), line);
	}

	@Test
	@DisplayName("a placeholder the caller does not supply is left as it is")
	void unsuppliedPlaceholderStays() throws IOException {
		JailMessages messages = messages("""
				Jail:
				   Quarry_Credit: "-%seconds%s, %remaining%s left"
				""");

		String line = messages.format(JailMessages.Key.QUARRY_CREDIT, Map.of("seconds", "5"));

		assertEquals("-5s, %remaining%s left", ChatColor.stripColor(line));
	}

	@Test
	@DisplayName("usage names the command it was given")
	void usageNamesTheCommand() throws IOException {
		JailMessages messages = messages("Jail:\n");

		String line = messages.usage("/glw jail volume <jailId> <part>");

		assertTrue(ChatColor.stripColor(line).contains("jail volume"), line);
	}
}

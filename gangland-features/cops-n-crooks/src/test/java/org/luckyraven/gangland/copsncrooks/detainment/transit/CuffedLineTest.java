package org.luckyraven.gangland.copsncrooks.detainment.transit;

import org.bukkit.ChatColor;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.testkit.PluginMocks;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P-CR04-1: the cuffed action-bar line, with the seconds to jail or the escort wording; both name the ways out. */
@DisplayName("CuffedLine - the cuffed countdown text")
class CuffedLineTest {

	@TempDir
	Path tempDir;

	@BeforeAll
	static void primeMoneySymbol() throws ReflectiveOperationException {
		Field field = Settings.class.getDeclaredField("moneySymbol");
		field.setAccessible(true);
		if (field.get(null) == null) field.set(null, "$");
	}

	/** A JailMessages over an empty file: every line is the in-code fallback, as on a fresh install. */
	private JailMessages messages() throws IOException {
		Path file = tempDir.resolve("jail_messages.yml");
		Files.writeString(file, "Jail:\n", StandardCharsets.UTF_8);
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		fileManager.addFile(new FileHandler(plugin, file.toFile()), false);
		return new JailMessages(fileManager);
	}

	@Test
	@DisplayName("with a timer: the seconds to jail, and sneak, bribe and crew named as the ways out")
	void timer_showsSeconds() throws IOException {
		String line = ChatColor.stripColor(CuffedLine.text(messages(), OptionalLong.of(12)));

		assertTrue(line.contains("12s"), line);
		assertTrue(line.contains("sneak"), line);
		assertTrue(line.contains("bribe"), line);
		assertTrue(line.contains("crew"), line);
		assertFalse(line.contains("%seconds%"), "the placeholder is filled: " + line);
	}

	@Test
	@DisplayName("escorted (no timer): the being-taken-in wording, no seconds, still naming the ways out")
	void escorted_showsNoSeconds() throws IOException {
		String line = ChatColor.stripColor(CuffedLine.text(messages(), OptionalLong.empty()));

		assertTrue(line.contains("being taken in"), line);
		assertTrue(line.contains("sneak"), line);
		assertTrue(line.chars().noneMatch(Character::isDigit), "no digits without a timer: " + line);
	}

	@Test
	@DisplayName("the text comes from jail_messages.yml: a custom Cuffed_Countdown is used with %seconds% filled")
	void countdownReadsTheFile() throws IOException {
		Path file = tempDir.resolve("jail_messages.yml");
		Files.writeString(file, "Jail:\n   Cuffed_Countdown: \"JAIL IN %seconds%\"\n", StandardCharsets.UTF_8);
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		fileManager.addFile(new FileHandler(plugin, file.toFile()), false);

		String line = ChatColor.stripColor(CuffedLine.text(new JailMessages(fileManager), OptionalLong.of(7)));

		assertTrue(line.equals("JAIL IN 7"), line);
	}
}

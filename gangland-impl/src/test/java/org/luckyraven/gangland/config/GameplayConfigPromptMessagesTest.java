package org.luckyraven.gangland.config;

import org.bukkit.ChatColor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.support.FakeMessageProvider;
import org.luckyraven.gangland.support.SettingsFixture;
import org.luckyraven.keystone.inventory.prompt.TextPromptMessages;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The six prompt lines as the bundled language files render them through the service's message seam. */
@DisplayName("GameplayConfig - text prompt messages")
class GameplayConfigPromptMessagesTest {

	@TempDir
	static Path tempDir;

	@ParameterizedTest
	@CsvSource({"en, cancel", "es, cancelar"})
	@DisplayName("every token is filled, and the cancel word is the bare word a player types")
	void promptMessages_fillTheirTokens(String language, String cancelWord) throws IOException {
		SettingsFixture.initializeMinimal(tempDir);
		Messages.init(bundled("/message/message_" + language + ".yml"));

		TextPromptMessages messages = GameplayConfig.promptMessages();

		assertEquals(cancelWord, messages.cancelWord(), "no prefix and no colour");
		assertTrue(messages.current("Steve").contains("Steve"));
		assertTrue(messages.instruction(messages.cancelWord()).contains(cancelWord));
		assertTrue(messages.tooLong(16).contains("16"));
		for (String line : List.of(messages.current("Steve"), messages.instruction(cancelWord), messages.cancelled(),
		                           messages.timedOut(), messages.tooLong(16))) {
			assertFalse(line.contains("%") || line.contains("<missing"), line);
			assertFalse(ChatColor.stripColor(line).isBlank());
		}
	}

	private static FakeMessageProvider bundled(String file) throws IOException {
		YamlConfiguration yaml;
		try (Reader reader = new InputStreamReader(
				GameplayConfigPromptMessagesTest.class.getResourceAsStream(file), StandardCharsets.UTF_8)) {
			yaml = YamlConfiguration.loadConfiguration(reader);
		}
		FakeMessageProvider provider = new FakeMessageProvider();
		for (String path : yaml.getKeys(true)) {
			if (yaml.isString(path)) provider.withString(path, yaml.getString(path));
		}
		return provider;
	}

}

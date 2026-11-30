package org.luckyraven.gangland.copsncrooks.command;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.22.0 bail: the replies of {@code /glw bail} are real text, carry their placeholders, ship in both languages and
 * match the in-code fallbacks. (The {@code bail} entry of commands.json shipped with fnd; {@code NewCommandsJsonEntriesTest}
 * pins it.)
 */
@DisplayName("/glw bail - messages")
class BailMessagesTest {

	private static final Map<CommandMessages.Key, List<String>> PLACEHOLDERS = Map.of(
			CommandMessages.Key.BAIL_PAID, List.of("%target%", "%cost%"),
			CommandMessages.Key.BAIL_RECEIVED, List.of("%payer%"),
			CommandMessages.Key.BAIL_SELF, List.of(),
			CommandMessages.Key.BAIL_TARGET_NOT_JAILED, List.of("%target%"),
			CommandMessages.Key.BAIL_PAYER_RESTRAINED, List.of(),
			CommandMessages.Key.BAIL_COOLDOWN, List.of(),
			CommandMessages.Key.BAIL_TARGET_CAP, List.of("%target%"),
			CommandMessages.Key.BAIL_INSUFFICIENT_FUNDS, List.of("%cost%"),
			CommandMessages.Key.BAIL_ECONOMY_ERROR, List.of(),
			CommandMessages.Key.BAIL_DISABLED, List.of());

	@Test
	@DisplayName("each Bail key has a non-blank fallback with its placeholders, none of them a TDD stub")
	void bailKeys_haveFallbacks() {
		for (Map.Entry<CommandMessages.Key, List<String>> entry : PLACEHOLDERS.entrySet()) {
			String fallback = entry.getKey().fallback;

			assertFalse(fallback.isBlank(), entry.getKey() + " is blank");
			assertFalse(fallback.contains("TDD stub"), entry.getKey() + " is still a stub");
			for (String placeholder : entry.getValue()) {
				assertTrue(fallback.contains(placeholder), entry.getKey() + " lacks " + placeholder);
			}
		}
	}

	@Test
	@DisplayName("the paid line reads like the page: 'You paid Steve's bail: $3,500.' through the money symbol")
	void paidLine_usesTheMoneySymbol() {
		assertTrue(CommandMessages.Key.BAIL_PAID.fallback.contains("%money_symbol%%cost%"));
		assertTrue(CommandMessages.Key.BAIL_RECEIVED.fallback.contains("You are free"));
	}

	@Test
	@DisplayName("commands.yml ships each Bail key with its fallback text; commands_es.yml translates it")
	void shippedInBothLanguages() throws IOException {
		YamlConfiguration en = load("/copsncrooks/commands.yml");
		YamlConfiguration es = load("/copsncrooks/commands_es.yml");

		for (Map.Entry<CommandMessages.Key, List<String>> entry : PLACEHOLDERS.entrySet()) {
			String path = entry.getKey().path;

			assertEquals(entry.getKey().fallback, en.getString(path), "en " + path);
			assertFalse(es.getString(path, "").isBlank(), "es " + path + " is blank");
			assertNotEquals(en.getString(path), es.getString(path), "es " + path + " is not translated");
			for (String placeholder : entry.getValue()) {
				assertTrue(es.getString(path).contains(placeholder), "es " + path + " lacks " + placeholder);
			}
		}
	}

	private static YamlConfiguration load(String resource) throws IOException {
		try (InputStream in = BailMessagesTest.class.getResourceAsStream(resource)) {
			assertNotNull(in, resource + " is not on the classpath");
			return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
	}
}

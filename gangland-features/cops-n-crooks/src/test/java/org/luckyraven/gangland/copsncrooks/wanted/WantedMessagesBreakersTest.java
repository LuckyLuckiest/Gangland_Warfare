package org.luckyraven.gangland.copsncrooks.wanted;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lane breakers, P-PB-5: the {@code Pursuit_Report.Breakers} line has a key with a fallback equal to the shipped English
 * text, is appended after Cost at the end of the Pursuit_Report block (C-28 append rule) of both languages, and carries
 * {@code %count%}.
 */
@DisplayName("WantedMessages - Pursuit_Report.Breakers")
class WantedMessagesBreakersTest {

	private static final String PATH = "Pursuit_Report.Breakers";

	private static String resource(String name) throws IOException {
		try (InputStream in = Objects.requireNonNull(
				WantedMessagesBreakersTest.class.getClassLoader().getResourceAsStream("copsncrooks/" + name))) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static YamlConfiguration yaml(String name) throws IOException {
		try (Reader reader = new InputStreamReader(Objects.requireNonNull(
				WantedMessagesBreakersTest.class.getClassLoader().getResourceAsStream("copsncrooks/" + name)),
		                                           StandardCharsets.UTF_8)) {
			return YamlConfiguration.loadConfiguration(reader);
		}
	}

	private static WantedMessages.Key key() {
		return WantedMessages.Key.valueOf("REPORT_BREAKERS");
	}

	@Test
	@DisplayName("Key.REPORT_BREAKERS is Pursuit_Report.Breakers with a non-blank fallback that carries %count%")
	void keyHasPathAndFallback() {
		WantedMessages.Key key = key();

		assertEquals(PATH, key.path);
		assertFalse(key.fallback.isBlank());
		assertTrue(key.fallback.contains("%count%"), key.fallback);
		assertTrue(key.fallback.toLowerCase().contains("breaker"), key.fallback);
	}

	@Test
	@DisplayName("the shipped English line equals the in-code fallback")
	void englishYamlEqualsFallback() throws IOException {
		assertEquals(key().fallback, yaml("wanted_messages.yml").getString(PATH));
	}

	@Test
	@DisplayName("the Spanish file has the line too, with %count%")
	void spanishYamlHasTheLine() throws IOException {
		String line = yaml("wanted_messages_es.yml").getString(PATH);

		assertTrue(line != null && line.contains("%count%"), String.valueOf(line));
	}

	@Test
	@DisplayName("English: the Breakers key sits after Cost and before the next top-level block (Breaking_News), exactly once, with a comment line above it")
	void appendedAfterCostInTheReportBlock() throws IOException {
		String text     = resource("wanted_messages.yml");
		int    cost     = text.indexOf("   Cost:");
		int    breakers = text.indexOf("   Breakers:");
		int    news     = text.indexOf("\nBreaking_News:");

		assertTrue(cost > 0, "has Cost");
		assertTrue(breakers > cost, "Breakers must come after Cost");
		assertTrue(news > breakers, "Breakers must stay inside the Pursuit_Report block");
		assertEquals(1, text.split("   Breakers:", -1).length - 1, "exactly one Breakers key");
		assertTrue(text.substring(0, breakers).stripTrailing().lines().reduce((a, b) -> b).orElse("").stripLeading()
		               .startsWith("#"), "a comment line above Breakers");
	}

	@Test
	@DisplayName("Spanish (a partial overlay): a Pursuit_Report block is appended at the end of the file and holds exactly one Breakers key")
	void spanishBlockAppended() throws IOException {
		String text  = resource("wanted_messages_es.yml");
		int    block = text.indexOf("\nPursuit_Report:");

		assertTrue(block > 0, "a Pursuit_Report block");
		assertEquals(1, text.split("\nPursuit_Report:", -1).length - 1, "exactly one top-level Pursuit_Report block");
		assertTrue(text.indexOf("   Breakers:") > block, "Breakers is inside that block");
		assertEquals(1, text.split("   Breakers:", -1).length - 1, "exactly one Breakers key");
		assertTrue(text.indexOf("\nDisguise:") < block, "appended after the existing blocks");
	}
}

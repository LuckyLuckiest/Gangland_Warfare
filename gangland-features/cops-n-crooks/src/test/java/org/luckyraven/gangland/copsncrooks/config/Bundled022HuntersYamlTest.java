package org.luckyraven.gangland.copsncrooks.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.MappingNode;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.22.0 hunters lane: the BUNDLED {@code hunters.yml}, {@code hunter_messages.yml} and {@code hunter_messages_es.yml}.
 * Every key is read by a loader (the file's key set is exactly the loader's), the file parses clean to the in-code
 * default, block style only, a comment above each key, and the message fallbacks equal the shipped text.
 */
@DisplayName("Bundled hunters.yml / hunter_messages(_es).yml - 0.22.0")
class Bundled022HuntersYamlTest {

	private static String resource(String name) throws IOException {
		try (InputStream in = Bundled022HuntersYamlTest.class.getClassLoader().getResourceAsStream(name)) {
			assertNotNull(in, name + " is not in the module jar");
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static NodeReader root(String yaml, String fileName, ConfigReport report) {
		return NodeReader.of(new ConfigParser().parse(Path.of(fileName), new StringReader(yaml), report).root(), report);
	}

	private static Set<String> keys(NodeReader reader, String... path) {
		NodeReader current = reader;
		for (int i = 0; i < path.length - 1; i++) {
			MappingNode mapping = current.get(path[i]).asMapping().orNull();
			assertNotNull(mapping, "missing mapping " + path[i]);
			current = NodeReader.of(mapping, new ConfigReport());
		}
		MappingNode last = current.get(path[path.length - 1]).asMapping().orNull();
		assertNotNull(last, "missing mapping " + path[path.length - 1]);
		return last.entries().keySet();
	}

	@Test
	@DisplayName("hunters.yml ships exactly the spec keys, parses with an empty report to the in-code default")
	void huntersYml_keysAndDefault() throws IOException {
		String       yaml   = resource("copsncrooks/hunters.yml");
		ConfigReport report = new ConfigReport();
		NodeReader   file   = root(yaml, "hunters.yml", report);

		// 0.22.0 licence lane appends Hunters.License at the END (mergeRule): the key set gains License, nothing else moves
		assertEquals(Set.of("Enabled", "Type", "Tiers", "Spawn", "Cooldown_Seconds", "Give_Up_Seconds", "Capture_Radius",
		                    "License"), keys(file, "Hunters"));
		assertEquals(Set.of("Enabled", "Price", "Days", "Contract_Cooldown_Seconds", "Contract_Minutes",
		                    "Compass_Update_Seconds", "Capture_Hold_Seconds", "Capture_Window_Seconds", "Fine_Share",
		                    "Fine_Share_Cap"),
		             keys(file, "Hunters", "License"));
		assertEquals(Set.of("1", "2", "3"), keys(file, "Hunters", "Tiers"));
		for (String tier : List.of("1", "2", "3")) {
			assertEquals(Set.of("Bounty", "Size"), keys(file, "Hunters", "Tiers", tier));
		}
		assertEquals(Set.of("Min_Distance", "Max_Distance", "Phase1_Min_Distance"), keys(file, "Hunters", "Spawn"));

		assertEquals(HunterSettings.DEFAULT, HunterSettings.parse(file));
		assertTrue(report.isEmpty(), () -> "bundled hunters.yml has issues: " + report.issues());
	}

	@Test
	@DisplayName("every bundled hunter file uses block style only and a comment line above every key")
	void blockStyleAndCommented() throws IOException {
		for (String name : List.of("hunters.yml", "hunter_messages.yml", "hunter_messages_es.yml")) {
			String       yaml  = resource("copsncrooks/" + name);
			List<String> lines = yaml.lines().toList();

			assertTrue(lines.stream().noneMatch(line -> !line.stripLeading().startsWith("#") && line.contains(": {")
			                                            && !line.contains("{}")), name + " uses a flow-style map");
			assertFalse(yaml.contains("§"), name + " carries a literal section sign");

			List<String> undocumented = new ArrayList<>();
			// every named key, the first child of a mapping and the first line of the file included, has a comment
			// line directly above it; only the numeric tier keys (1:, 2:, 3:) are exempt
			for (int i = 0; i < lines.size(); i++) {
				String line = lines.get(i);
				if (!line.matches("\\s*[A-Z][A-Za-z0-9_]*:.*")) continue;
				if (i == 0 || !lines.get(i - 1).strip().startsWith("#")) {
					undocumented.add(line.strip());
				}
			}
			assertTrue(undocumented.isEmpty(), name + ": no comment above " + undocumented);
		}
	}

	@Test
	@DisplayName("hunter_messages.yml has a line for every HunterMessages.Key, equal to the in-code fallback; _es has the same keys")
	void messagesMatchKeysAndFallbacks() throws IOException {
		ConfigReport report  = new ConfigReport();
		NodeReader   english = root(resource("copsncrooks/hunter_messages.yml"), "hunter_messages.yml", report);
		NodeReader   spanish = root(resource("copsncrooks/hunter_messages_es.yml"), "hunter_messages_es.yml", report);

		Set<String> expected = new java.util.LinkedHashSet<>();
		for (HunterMessages.Key key : HunterMessages.Key.values()) {
			expected.add(key.path.substring("Hunters.Messages.".length()));
		}
		assertEquals(expected, keys(english, "Hunters", "Messages"));
		assertEquals(expected, keys(spanish, "Hunters", "Messages"));

		NodeReader messages = NodeReader.of(english.get("Hunters").asMapping().orNull(), report);
		MappingNode block   = messages.get("Messages").asMapping().orNull();
		NodeReader  lines   = NodeReader.of(block, report);
		for (HunterMessages.Key key : HunterMessages.Key.values()) {
			String name = key.path.substring("Hunters.Messages.".length());
			assertEquals(key.fallback, lines.get(name).asString().orDefault("<missing>"), name + " fallback != YAML");
			assertFalse(key.fallback.isBlank(), name + " has no text");
		}
		assertTrue(report.isEmpty(), () -> "issues: " + report.issues());
	}

	@Test
	@DisplayName("C-72 (replaces C-66 Q2): capture needs no Respawn settings; Capture_Window_Seconds has a block comment and the old text is gone")
	void captureWindowComment() throws IOException {
		String yaml  = resource("copsncrooks/hunters.yml");
		int    key   = yaml.indexOf("Capture_Window_Seconds: 15");
		assertTrue(key > 0, "the shipped file lacks 'Capture_Window_Seconds: 15'");
		int    start = yaml.lastIndexOf("Capture_Hold_Seconds:", key);
		String comment = yaml.substring(start, key);

		assertTrue(comment.contains("#"), "the key carries a block comment");
		assertTrue(comment.toLowerCase(java.util.Locale.ROOT).contains("window"), comment);
		assertTrue(comment.contains("killing hit"), "the window opens on the killing hit: " + comment);
		assertTrue(comment.contains("lethal hit"), "the comment names the lethal hit: " + comment);
		assertFalse(comment.contains("starts a capture"), "the window does not open when a capture starts: " + comment);
		assertFalse(yaml.contains("non-default"), "the 'capture needs non-default Respawn settings' text is gone");
		assertFalse(yaml.matches("(?s).*[^.]Respawn\\.Enable.*"), "any mention of the keys says User.Death.Respawn.*");
	}
}

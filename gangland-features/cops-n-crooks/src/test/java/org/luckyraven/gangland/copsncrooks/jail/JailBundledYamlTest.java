package org.luckyraven.gangland.copsncrooks.jail;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.MappingNode;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The bundled {@code copsncrooks/jail.yml}, {@code jail_messages.yml} and {@code jail_messages_es.yml} of the playable
 * jail: the file equals {@code JailSettings.DEFAULT}, every message key has its text in both languages, and the
 * in-code fallback of each key equals the English text.
 */
@DisplayName("jail.yml / jail_messages(_es).yml as bundled")
class JailBundledYamlTest {

	private static final Pattern PLACEHOLDER = Pattern.compile("%[a-z_]+%");

	private static String resource(String name) throws IOException {
		try (InputStream in = Objects.requireNonNull(JailBundledYamlTest.class.getClassLoader()
		                                                                      .getResourceAsStream(name), name)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static NodeReader root(String name, ConfigReport report) throws IOException {
		return NodeReader.of(new ConfigParser().parse(Path.of(name), new StringReader(resource(name)), report).root(),
		                     report);
	}

	private static NodeReader jailSection(String name, ConfigReport report) throws IOException {
		MappingNode section = root(name, report).get("Jail").asMapping().orNull();
		assertNotNull(section, name + " has no Jail section");
		return NodeReader.of(section, report);
	}

	private static NodeReader sub(NodeReader parent, String key) {
		NodeReader child = parent.get(key).asMapping().reader();
		assertNotNull(child, "no " + key + " block");
		return child;
	}

	private static Set<String> keys(NodeReader reader) {
		Set<String> found = new LinkedHashSet<>();
		for (String key : reader.keys()) found.add(key);
		return found;
	}

	private static String path(JailMessages.Key key) {
		return key.path.substring("Jail.".length());
	}

	@Test
	@DisplayName("jail.yml read by JailSettings.parse is exactly JailSettings.DEFAULT")
	void fileEqualsDefault() throws IOException {
		ConfigReport report = new ConfigReport();

		assertEquals(JailSettings.DEFAULT, JailSettings.parse(jailSection("copsncrooks/jail.yml", report)));
		assertTrue(report.isEmpty(), "the bundled file reads without warnings");
	}

	@Test
	@DisplayName("jail.yml carries every key of the brief, in block style with Capitalized_Underscore names")
	void fileHasEveryKey() throws IOException {
		ConfigReport report = new ConfigReport();
		NodeReader   jail   = jailSection("copsncrooks/jail.yml", report);

		assertTrue(jail.get("Enabled").asBool().orDefault(false), "Enabled");
		assertFalse(sub(jail, "Visuals").get("Blind_In_Jail").asBool().orDefault(true), "Blind_In_Jail");
		Set<String> quarry = keys(sub(jail, "Quarry"));
		for (String key : new String[] {"Enabled", "Seconds_Per_Block", "Max_Share", "Pace_Millis", "Materials"})
			assertTrue(quarry.contains(key), "Quarry." + key);
		assertEquals(Set.of("Bread", "Apple", "Cooked_Beef"), keys(sub(sub(jail, "Commissary"), "Items")));
		assertTrue(sub(jail, "Yard").get("Enabled").asBool().orDefault(false), "Yard.Enabled");

		String text = resource("copsncrooks/jail.yml");
		assertFalse(text.contains("{"), "no inline flow maps");
		assertFalse(text.contains("§"), "no literal section-sign colour codes");
	}

	@Test
	@DisplayName("every JailMessages key is in jail_messages.yml and its in-code fallback is that text")
	void everyMessageKeyIsBundledAndMatchesItsFallback() throws IOException {
		NodeReader jail = jailSection("copsncrooks/jail_messages.yml", new ConfigReport());

		for (JailMessages.Key key : JailMessages.Key.values()) {
			String text = jail.get(path(key)).asString().orNull();
			assertNotNull(text, key.path + " is missing from jail_messages.yml");
			assertFalse(text.isBlank(), key.path);
			assertEquals(text, key.fallback, key.path + ": fallback differs from the bundled English text");
		}
	}

	@Test
	@DisplayName("jail_messages_es.yml has every key, with the same %placeholders% as the English line")
	void spanishHasEveryKeyAndPlaceholder() throws IOException {
		NodeReader en = jailSection("copsncrooks/jail_messages.yml", new ConfigReport());
		NodeReader es = jailSection("copsncrooks/jail_messages_es.yml", new ConfigReport());

		for (JailMessages.Key key : JailMessages.Key.values()) {
			String english = en.get(path(key)).asString().orNull();
			String spanish = es.get(path(key)).asString().orNull();
			assertNotNull(spanish, key.path + " is missing from jail_messages_es.yml");
			assertEquals(placeholders(english), placeholders(spanish), key.path);
		}
	}

	private static Set<String> placeholders(String line) {
		Set<String> found   = new LinkedHashSet<>();
		Matcher     matcher = PLACEHOLDER.matcher(line == null ? "" : line);
		while (matcher.find()) found.add(matcher.group());
		return found;
	}
}

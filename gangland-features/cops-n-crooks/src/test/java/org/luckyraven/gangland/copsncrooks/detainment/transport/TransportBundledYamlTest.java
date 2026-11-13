package org.luckyraven.gangland.copsncrooks.detainment.transport;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.22.0 lane transport: the bundled {@code copsncrooks/transport.yml} and the two message files read by the loaders,
 * and carry the owner's house style (block maps, Capitalized_Underscore keys, a comment above every key).
 */
@DisplayName("transport yaml files shipped in the module jar")
class TransportBundledYamlTest {

	private static final Pattern FLOW_MAP = Pattern.compile("(?m)^[^#\\n]*\\{");
	private static final Pattern KEY_WORD = Pattern.compile("[A-Z][a-z0-9]*(_[A-Z][a-z0-9]*)*");

	/** path, shipped value (the brief's yamlKeys table) */
	private static final Object[][] KEYS = {
			{"Transport.Enabled", true},
			{"Transport.Escort_Size", 2},
			{"Transport.Leash_Distance", 4.0},
			{"Transport.Max_Distance", 300.0},
			{"Transport.Max_Seconds", 180},
			{"Transport.Alert.Enabled", true},
			{"Transport.Alert.Interval_Seconds", 10},
	};

	private static String read(String name) throws IOException {
		String path = "copsncrooks/" + name + ".yml";
		try (InputStream in = TransportBundledYamlTest.class.getClassLoader().getResourceAsStream(path)) {
			assertNotNull(in, path + " is not bundled");
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static YamlConfiguration yaml(String name) throws IOException {
		return YamlConfiguration.loadConfiguration(new StringReader(read(name)));
	}

	@Test
	@DisplayName("transport.yml carries every key of the brief with its shipped value")
	void shippedValues() throws IOException {
		YamlConfiguration yaml = yaml("transport");

		for (Object[] key : KEYS) {
			String path = (String) key[0];
			assertTrue(yaml.isSet(path), path + " is missing from transport.yml");
			assertEquals(key[1], yaml.get(path), path);
		}
	}

	@Test
	@DisplayName("the shipped file reads as exactly TransportSettings.DEFAULT")
	void shippedFileEqualsDefault() throws IOException {
		assertEquals(new TransportSettings(true, 2, 4.0, 300.0, 180, true, 10), TransportSettings.from(yaml("transport")));
		assertEquals(TransportSettings.DEFAULT, TransportSettings.from(yaml("transport")));
	}

	@Test
	@DisplayName("it has no key the loader does not read")
	void noExtraKeys() throws IOException {
		Set<String> expected = Set.of("Transport", "Transport.Enabled", "Transport.Escort_Size",
		                              "Transport.Leash_Distance", "Transport.Max_Distance", "Transport.Max_Seconds",
		                              "Transport.Alert", "Transport.Alert.Enabled", "Transport.Alert.Interval_Seconds");

		assertEquals(expected, yaml("transport").getKeys(true));
	}

	@Test
	@DisplayName("a header box, block-style maps only, Capitalized_Underscore keys, a comment above every key")
	void houseStyle() throws IOException {
		String text = read("transport");

		assertTrue(text.startsWith("#"), "no header box");
		assertFalse(FLOW_MAP.matcher(text).find(), "inline flow syntax");
		for (String path : yaml("transport").getKeys(true)) {
			for (String segment : path.split("\\.")) {
				assertTrue(KEY_WORD.matcher(segment).matches(), segment + " is not Capitalized_Underscore");
			}
		}
		for (Object[] key : KEYS) {
			String   path = (String) key[0];
			String[] part = path.split("\\.");
			String   leaf = part[part.length - 1];
			assertTrue(Pattern.compile("(?m)^[ \\t]*#.*\\R[ \\t]*" + leaf + ":").matcher(text).find(),
			           "no comment directly above " + path);
		}
	}

	@Test
	@DisplayName("both message files are bundled, start with a comment and share one key set")
	void messageFiles() throws IOException {
		for (String name : List.of("transport_messages", "transport_messages_es")) {
			assertTrue(read(name).startsWith("#"), name + " has no header comment");
			assertFalse(FLOW_MAP.matcher(read(name)).find(), name + " uses inline flow syntax");
		}

		Set<String> english = yaml("transport_messages").getKeys(true);
		assertEquals(Set.of("Prisoner_Title", "Alert", "Rescued", "Arrived"), english);
		assertEquals(english, yaml("transport_messages_es").getKeys(true));
	}
}

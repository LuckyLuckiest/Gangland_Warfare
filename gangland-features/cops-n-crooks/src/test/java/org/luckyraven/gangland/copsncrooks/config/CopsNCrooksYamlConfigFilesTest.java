package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.crime.Crimes;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 0.22.0 fnd: the 13 new YAML names are registered at the end of FILES and bundled as header-only stubs. */
@DisplayName("0.22.0 fnd - new YAML files registered and bundled")
class CopsNCrooksYamlConfigFilesTest {

	private static final List<String> NEW_FILES = List.of("record", "record_messages", "record_messages_es", "jail",
	                                                      "jail_messages", "jail_messages_es", "transport",
	                                                      "transport_messages", "transport_messages_es", "gang_heat",
	                                                      "gang_heat_messages", "gang_heat_messages_es", "breakers");

	/** config file to its root key; every one carries only {@code Enabled: true}. */
	private static final Map<String, String> CONFIGS = Map.of("record", "Record", "jail", "Jail", "transport",
	                                                         "Transport", "gang_heat", "Gang_Heat", "breakers",
	                                                         "Breakers");

	/** an inline flow map on a non-comment line; braces inside comments are fine. */
	private static final Pattern FLOW_MAP = Pattern.compile("(?m)^[^#\\n]*:\\s*\\{");

	@Test
	@DisplayName("the 0.21.x names keep their place and the 13 new names follow once each in the listed order")
	void newFilesRegisteredAndBundled() {
		List<String> files = List.of(CopsNCrooksYamlConfig.FILES);

		assertEquals(List.of("cops", "cop_roles", "cop_radio_messages", "cop_radio_messages_es", "wanted",
		                     "wanted_messages", "wanted_messages_es", "detainment", "setup", "commands", "commands_es"),
		             files.subList(0, 11));
		int previous = 10;
		for (String name : NEW_FILES) {
			assertEquals(1, Collections.frequency(files, name), name + " must be registered exactly once in " + files);
			int index = files.indexOf(name);
			assertTrue(index > previous, name + " is missing, before the 0.21.x names or out of order in " + files);
			previous = index;
			assertNotNull(getClass().getClassLoader().getResource(CopsNCrooksYamlConfig.DIRECTORY + "/" + name + ".yml"),
			              name + ".yml is not bundled in the module jar");
		}
	}

	@Test
	@DisplayName("each config stub parses with only <Root>.Enabled = true, behind a header comment")
	void stubsParseWithEnabledTrue() throws IOException {
		for (Map.Entry<String, String> entry : CONFIGS.entrySet()) {
			String text = read(entry.getKey());
			YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new StringReader(text));

			assertTrue(text.startsWith("#"), entry.getKey() + ".yml has no header box");
			assertTrue(yaml.getBoolean(entry.getValue() + ".Enabled"), entry.getValue() + ".Enabled is not true");
			assertTrue(yaml.isBoolean(entry.getValue() + ".Enabled"), entry.getValue() + ".Enabled is not a boolean");
			assertFalse(FLOW_MAP.matcher(text).find(), entry.getKey() + ".yml uses inline flow syntax");
		}
	}

	@Test
	@DisplayName("each message stub is a valid YAML document behind a header comment")
	void messageStubsParse() throws IOException {
		for (String name : NEW_FILES) {
			if (!name.contains("_messages")) {
				continue;
			}
			String text = read(name);

			assertTrue(text.startsWith("#"), name + ".yml has no header comment");
			assertDoesNotThrow(() -> new YamlConfiguration().loadFromString(text), name + ".yml is not valid YAML");
		}
	}

	@Test
	@DisplayName("Crimes.JAILBREAK is the id wanted.yml weights at 450")
	void jailbreakWeightMatchesWantedYml() throws IOException {
		YamlConfiguration wanted = YamlConfiguration.loadConfiguration(new StringReader(read("wanted")));
		List<String> keys = wanted.getKeys(true).stream().filter(key -> key.endsWith("." + Crimes.JAILBREAK)).toList();

		assertEquals("Jailbreak", Crimes.JAILBREAK);
		assertFalse(keys.isEmpty(), "wanted.yml has no weight for " + Crimes.JAILBREAK);
		for (String key : keys) {
			assertEquals(450, wanted.getInt(key), key);
		}
	}

	private String read(String name) throws IOException {
		String path = CopsNCrooksYamlConfig.DIRECTORY + "/" + name + ".yml";
		try (InputStream in = getClass().getClassLoader().getResourceAsStream(path)) {
			assertNotNull(in, path + " is not bundled");
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}

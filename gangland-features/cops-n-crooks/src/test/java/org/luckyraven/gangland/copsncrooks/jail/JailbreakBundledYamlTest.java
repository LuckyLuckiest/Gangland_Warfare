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
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The bundled {@code copsncrooks/jail.yml} carries the {@code Jail.Jailbreak} block of the brief, appended at the end
 * of the file, and it reads as {@code JailSettings.Jailbreak.DEFAULT}.
 */
@DisplayName("jail.yml - Jail.Jailbreak as bundled")
class JailbreakBundledYamlTest {

	private static String resource(String name) throws IOException {
		try (InputStream in = Objects.requireNonNull(JailbreakBundledYamlTest.class.getClassLoader()
		                                                                           .getResourceAsStream(name), name)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static NodeReader jailSection(ConfigReport report) throws IOException {
		NodeReader root = NodeReader.of(new ConfigParser().parse(Path.of("copsncrooks/jail.yml"),
		                                                         new StringReader(resource("copsncrooks/jail.yml")),
		                                                         report).root(), report);
		MappingNode section = root.get("Jail").asMapping().orNull();
		assertNotNull(section, "no Jail section");
		return NodeReader.of(section, report);
	}

	@Test
	@DisplayName("Jail.Jailbreak has the four keys with the shipped values")
	void blockHasTheFourKeys() throws IOException {
		ConfigReport report = new ConfigReport();
		NodeReader   block  = jailSection(report).get("Jailbreak").asMapping().reader();

		assertNotNull(block, "no Jailbreak block");
		assertTrue(block.get("Enabled").asBool().orDefault(false), "Enabled");
		assertEquals("CRACKED_STONE_BRICKS", block.get("Wall_Material").asString().orNull());
		assertEquals(8, block.get("Hold_Seconds").asInt().orDefault(-1));
		assertTrue(block.get("Smuggle_Lockpicks").asBool().orDefault(false), "Smuggle_Lockpicks");
	}

	@Test
	@DisplayName("the file read by JailSettings.parse has the default jailbreak, without warnings")
	void fileJailbreakEqualsDefault() throws IOException {
		ConfigReport report = new ConfigReport();

		JailSettings.Jailbreak read = JailSettings.parse(jailSection(report)).jailbreak();

		assertTrue(read.enabled(), "the shipped block is on");
		assertEquals(JailSettings.Jailbreak.DEFAULT, read);
		assertTrue(report.isEmpty(), "the bundled file reads without warnings");
	}

	@Test
	@DisplayName("the Jailbreak block is the last block of the file, in block style")
	void blockIsLastAndBlockStyle() throws IOException {
		String text = resource("copsncrooks/jail.yml");

		assertTrue(text.indexOf("Jailbreak:") > text.indexOf("   Yard:"), "appended after Yard (merge rule)");
		assertFalse(text.substring(text.indexOf("Jailbreak:")).contains("{"), "no inline flow maps");
	}
}

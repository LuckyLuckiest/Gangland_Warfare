package org.luckyraven.gangland.copsncrooks.place.breaker;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The BUNDLED {@code copsncrooks/breakers.yml} (0.22.0 breakers): the nine spec keys, commented, block style, equal to the code defaults. */
@DisplayName("Bundled breakers.yml")
class BundledBreakersYamlTest {

	private static final Set<String> KEYS = Set.of("Enabled", "Restore_Seconds", "Stun_Radius", "Slowness_Level",
	                                              "Slowness_Seconds", "Damage", "Max_Blocks", "Arrow_Trigger",
	                                              "Bullet_Trigger");

	private static String resource() throws IOException {
		try (InputStream in = Objects.requireNonNull(
				BundledBreakersYamlTest.class.getClassLoader().getResourceAsStream("copsncrooks/breakers.yml"))) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static NodeReader file(String yaml, ConfigReport report) {
		return NodeReader.of(new ConfigParser().parse(Path.of("breakers.yml"), new StringReader(yaml), report).root(),
		                     report);
	}

	@Test
	@DisplayName("parses with no issue and equals BreakerSettings.DEFAULT (the spec values), from keys the file really carries")
	void parsesEqualToDefault() throws IOException {
		ConfigReport report = new ConfigReport();

		BreakerSettings parsed = BreakerSettings.parse(file(resource(), report));

		assertEquals(new BreakerSettings(true, 90, 6.0, 2, 5, 4.0, 400, true, true), parsed);
		assertEquals(BreakerSettings.DEFAULT, parsed);
		assertTrue(report.issues().isEmpty(), report.issues().toString());
		assertTrue(resource().contains("Restore_Seconds:"), "the file carries the keys (the fnd stub has only Enabled)");
	}

	@Test
	@DisplayName("the Breakers block has exactly the nine spec keys")
	void hasExactlyTheSpecKeys() throws IOException {
		ConfigReport report   = new ConfigReport();
		NodeReader   breakers = file(resource(), report).get("Breakers").asMapping().reader();
		assertNotNull(breakers, "Breakers block present");

		Set<String> keys = new LinkedHashSet<>();
		breakers.keys().forEach(keys::add);

		assertEquals(KEYS, keys);
	}

	@Test
	@DisplayName("every key has a comment line above it, block style only, no flow maps")
	void commentedBlockStyle() throws IOException {
		String yaml = resource();
		for (String key : KEYS) {
			int at = yaml.indexOf(key + ":");
			assertTrue(at > 0, key + " present");
			assertTrue(yaml.substring(0, at).stripTrailing().lines().reduce((a, b) -> b).orElse("").stripLeading()
			               .startsWith("#"), key + " has a comment line above it");
		}
		assertFalse(yaml.lines().anyMatch(l -> !l.stripLeading().startsWith("#") && l.contains("{")),
		            "no inline flow maps");
	}
}

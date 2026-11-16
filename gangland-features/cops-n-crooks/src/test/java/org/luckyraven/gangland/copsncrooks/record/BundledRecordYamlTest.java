package org.luckyraven.gangland.copsncrooks.record;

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

/** The BUNDLED {@code copsncrooks/record.yml} (0.22.0): the ten spec keys, commented, block style, equal to the code defaults. */
@DisplayName("Bundled record.yml")
class BundledRecordYamlTest {

	private static final Set<String> KEYS = Set.of("Enabled", "Bounty_Per_Heat", "Recognized", "Dead_Or_Alive",
	                                              "Cool_Share_Per_Day", "No_District", "Payoff", "Recognize");

	private static String resource() throws IOException {
		try (InputStream in = Objects.requireNonNull(
				BundledRecordYamlTest.class.getClassLoader().getResourceAsStream("copsncrooks/record.yml"))) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static NodeReader file(String yaml, ConfigReport report) {
		return NodeReader.of(new ConfigParser().parse(Path.of("record.yml"), new StringReader(yaml), report).root(),
		                     report);
	}

	@Test
	@DisplayName("parses with no issue and equals RecordSettings.DEFAULT (the spec values)")
	void parsesEqualToDefault() throws IOException {
		ConfigReport report = new ConfigReport();

		RecordSettings parsed = RecordSettings.parse(file(resource(), report));

		assertEquals(new RecordSettings(true, 10.0, 1000, 10000, 0.25, "City", 8.0, 1.0, 24.0, 120), parsed);
		assertEquals(RecordSettings.DEFAULT, parsed);
		assertTrue(report.issues().isEmpty(), report.issues().toString());
	}

	@Test
	@DisplayName("the Record block has exactly the spec keys, Payoff and Recognize with two keys each")
	void hasExactlyTheSpecKeys() throws IOException {
		ConfigReport report = new ConfigReport();
		NodeReader   record = file(resource(), report).get("Record").asMapping().reader();
		assertNotNull(record, "Record block present");

		Set<String> top = new LinkedHashSet<>();
		record.keys().forEach(top::add);
		NodeReader payoffBlock    = record.get("Payoff").asMapping().reader();
		NodeReader recognizeBlock = record.get("Recognize").asMapping().reader();
		assertNotNull(payoffBlock, "Record.Payoff block present");
		assertNotNull(recognizeBlock, "Record.Recognize block present");
		Set<String> payoff = new LinkedHashSet<>();
		payoffBlock.keys().forEach(payoff::add);
		Set<String> recognize = new LinkedHashSet<>();
		recognizeBlock.keys().forEach(recognize::add);

		assertEquals(KEYS, top);
		assertEquals(Set.of("Station_Radius", "Multiplier"), payoff);
		assertEquals(Set.of("Sight_Range", "Cooldown_Seconds"), recognize);
	}

	@Test
	@DisplayName("every key of the file is read by RecordSettings: no unknown-key issue on the Record block")
	void everyKeyIsRead() throws IOException {
		ConfigReport report = new ConfigReport();

		RecordSettings.parse(file(resource(), report));

		assertTrue(report.issues().stream().noneMatch(i -> i.path() != null && i.path().contains("Record")),
		           () -> "Record issues: " + report.issues());
		assertTrue(resource().contains("Bounty_Per_Heat:"), "the file carries the keys (a stub has none)");
	}

	@Test
	@DisplayName("every key has a comment line above it, block style only, no flow maps")
	void commentedBlockStyle() throws IOException {
		String yaml = resource();
		for (String key : new String[]{"Enabled", "Bounty_Per_Heat", "Recognized", "Dead_Or_Alive", "Cool_Share_Per_Day",
		                               "No_District", "Station_Radius", "Multiplier", "Sight_Range",
		                               "Cooldown_Seconds"}) {
			int at = yaml.indexOf(key + ":");
			assertTrue(at > 0, key + " present");
			assertTrue(yaml.substring(0, at).stripTrailing().lines().reduce((a, b) -> b).orElse("").stripLeading()
			               .startsWith("#"), key + " has a comment line above it");
		}
		assertFalse(yaml.lines().anyMatch(l -> !l.stripLeading().startsWith("#") && l.contains("{")),
		            "no inline flow maps");
	}
}

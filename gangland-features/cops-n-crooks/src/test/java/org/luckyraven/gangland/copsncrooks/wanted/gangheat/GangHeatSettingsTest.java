package org.luckyraven.gangland.copsncrooks.wanted.gangheat;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.MappingNode;
import org.luckyraven.keystone.persistence.config.NodeReader;
import org.luckyraven.keystone.testkit.PluginMocks;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link GangHeatSettings} (0.22.0, D-22-43/44): the nine knobs of {@code Gang_Heat} in {@code copsncrooks/gang_heat.yml}
 * with their spec defaults, a tolerant reader and the bundled file.
 */
@DisplayName("GangHeatSettings - Gang_Heat block of gang_heat.yml")
class GangHeatSettingsTest {

	/** The SPEC-0.22.0 section 8 defaults, spelled out so the test does not lean on the constant under test. */
	private static final GangHeatSettings SPEC = new GangHeatSettings(true, 1.0, 1500, 10, 0.75, 2, 180, 10, 60);

	private static final Pattern FLOW_MAP = Pattern.compile("(?m)^[^#\\n]*:\\s*\\{");

	@TempDir
	Path tempDir;

	private static NodeReader root(String yaml) {
		ConfigReport report = new ConfigReport();
		return NodeReader.of(new ConfigParser().parse(Path.of("gang_heat.yml"), new StringReader(yaml), report).root(),
		                     report);
	}

	private static String bundled() throws IOException {
		try (InputStream in = Objects.requireNonNull(
				GangHeatSettingsTest.class.getClassLoader().getResourceAsStream("copsncrooks/gang_heat.yml"))) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	@Test
	@DisplayName("the shipped defaults are 1.0 / 1500 / 10 / 0.75 and a raid of 2 stars, 180 s, 10 min pending, 60 min income loss")
	void defaultsAreTheSpecValues() {
		assertEquals(SPEC, GangHeatSettings.DEFAULT);
	}

	@Test
	@DisplayName("a null file root, an empty file or a missing Gang_Heat block is the default")
	void missingBlockIsDefault() {
		assertEquals(SPEC, GangHeatSettings.parse(null));
		assertEquals(SPEC, GangHeatSettings.parse(root("Other:\n   Key: 1\n")));
	}

	@Test
	@DisplayName("every key is read; a key the file lacks keeps its default")
	void keysAreRead() {
		GangHeatSettings parsed = GangHeatSettings.parse(root("""
				Gang_Heat:
				   Enabled: false
				   Per_Heat: 2.5
				   Raid_At: 900
				   Cool_Per_Minute: 20
				   Warn_Share: 0.5
				   Raid:
				      Stars: 3
				      Duration_Seconds: 60
				      Pending_Minutes: 5
				      Income_Loss_Minutes: 30
				"""));

		assertEquals(new GangHeatSettings(false, 2.5, 900, 20, 0.5, 3, 60, 5, 30), parsed);

		GangHeatSettings partial = GangHeatSettings.parse(root("Gang_Heat:\n   Raid_At: 700\n   Raid:\n      Stars: 4\n"));
		assertEquals(new GangHeatSettings(true, 1.0, 700, 10, 0.75, 4, 180, 10, 60), partial);
	}

	@Test
	@DisplayName("nonsense values are clamped: Raid_At and Stars at least 1, cooling and times not negative, Warn_Share within 0..1")
	void valuesAreClamped() {
		GangHeatSettings parsed = GangHeatSettings.parse(root("""
				Gang_Heat:
				   Per_Heat: -3.0
				   Raid_At: -5
				   Cool_Per_Minute: -2
				   Warn_Share: 7.0
				   Raid:
				      Stars: 0
				      Duration_Seconds: -9
				      Pending_Minutes: -1
				      Income_Loss_Minutes: -4
				"""));

		assertEquals(0.0, parsed.perHeat());
		assertEquals(1, parsed.raidAt());
		assertEquals(0, parsed.coolPerMinute());
		assertEquals(1.0, parsed.warnShare());
		assertEquals(1, parsed.raidStars());
		assertEquals(0, parsed.raidDurationSeconds());
		assertEquals(0, parsed.pendingMinutes());
		assertEquals(0, parsed.incomeLossMinutes());
	}

	@Test
	@DisplayName("the bundled gang_heat.yml parses to the spec defaults with an empty report, block style only")
	void bundledFileEqualsSpec() throws IOException {
		String       text   = bundled();
		ConfigReport report = new ConfigReport();
		NodeReader   file   = NodeReader.of(new ConfigParser().parse(Path.of("gang_heat.yml"), new StringReader(text),
		                                                              report).root(), report);

		assertEquals(SPEC, GangHeatSettings.parse(file));
		assertTrue(report.issues().isEmpty(), () -> "bundled gang_heat.yml has issues: " + report.issues());
		assertFalse(FLOW_MAP.matcher(text).find(), "gang_heat.yml uses inline flow syntax");
		assertTrue(text.startsWith("#"), "gang_heat.yml has no header box");
	}

	@Test
	@DisplayName("the bundled file carries exactly the documented keys, each with a comment above it")
	void bundledKeysAndComments() throws IOException {
		String       text   = bundled();
		ConfigReport report = new ConfigReport();
		NodeReader   file   = NodeReader.of(new ConfigParser().parse(Path.of("gang_heat.yml"), new StringReader(text),
		                                                              report).root(), report);

		MappingNode block = file.get("Gang_Heat").asMapping().orNull();
		assertNotNull(block, "Gang_Heat block");
		assertEquals(Set.of("Enabled", "Per_Heat", "Raid_At", "Cool_Per_Minute", "Warn_Share", "Raid"),
		             block.entries().keySet());
		MappingNode raid = NodeReader.of(block, report).get("Raid").asMapping().orNull();
		assertNotNull(raid, "Gang_Heat.Raid block");
		assertEquals(Set.of("Stars", "Duration_Seconds", "Pending_Minutes", "Income_Loss_Minutes"),
		             raid.entries().keySet());

		var lines = text.lines().toList();
		for (int i = 0; i < lines.size(); i++) {
			if (lines.get(i).matches("\\s*[A-Z][A-Za-z0-9_]*:.*")) {
				assertTrue(i > 0 && lines.get(i - 1).strip().startsWith("#"), "no comment above: " + lines.get(i).strip());
			}
		}
	}

	@Test
	@DisplayName("Source(FileManager) reads gang_heat.yml; Source(fixed) returns the value it was given")
	void sourceReadsTheFileOrIsFixed() throws IOException {
		JavaPlugin  plugin  = PluginMocks.plugin(tempDir);
		FileManager manager = new FileManager(plugin);
		Path        file    = tempDir.resolve("gang_heat.yml");
		Files.writeString(file, "Gang_Heat:\n   Raid_At: 900\n   Raid:\n      Stars: 3\n", StandardCharsets.UTF_8);
		FileHandler handler = new FileHandler(plugin, file.toFile());
		manager.addFile(handler, false);

		GangHeatSettings.Source source = new GangHeatSettings.Source(manager);
		assertEquals(new GangHeatSettings(true, 1.0, 900, 10, 0.75, 3, 180, 10, 60), source.get());

		// a reload re-reads the file: the edited value is seen, a source that cached its first read would still say 900
		Files.writeString(file, "Gang_Heat:\n   Raid_At: 700\n   Raid:\n      Stars: 4\n", StandardCharsets.UTF_8);
		handler.reloadData();
		source.onInitialize(true);
		assertEquals(new GangHeatSettings(true, 1.0, 700, 10, 0.75, 4, 180, 10, 60), source.get());

		Files.writeString(file, "Gang_Heat:\n   Raid_At: 650\n", StandardCharsets.UTF_8);
		handler.reloadData();
		source.reload();
		assertEquals(650, source.get().raidAt());

		GangHeatSettings fixed = new GangHeatSettings(false, 1.0, 5, 1, 0.5, 1, 1, 1, 1);
		assertEquals(fixed, new GangHeatSettings.Source(fixed).get());
	}

	@Test
	@DisplayName("Source(FileManager) with no gang_heat file registered is the default, not an exception")
	void sourceWithoutFileIsDefault() {
		FileManager manager = new FileManager(PluginMocks.plugin(tempDir));

		assertEquals(SPEC, new GangHeatSettings.Source(manager).get());
	}
}

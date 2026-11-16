package org.luckyraven.gangland.copsncrooks.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockSettings;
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
 * 0.22.0 roadblocks lane: the BUNDLED {@code roadblocks.yml}. Its key set is exactly the loader's, it parses clean to the
 * in-code default, block style only, a comment above each key.
 */
@DisplayName("Bundled roadblocks.yml - 0.22.0")
class Bundled022RoadblocksYamlTest {

	private static String resource(String name) throws IOException {
		try (InputStream in = Bundled022RoadblocksYamlTest.class.getClassLoader().getResourceAsStream(name)) {
			assertNotNull(in, name + " is not in the module jar");
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static NodeReader root(String yaml, ConfigReport report) {
		return NodeReader.of(new ConfigParser().parse(Path.of("roadblocks.yml"), new StringReader(yaml), report).root(),
		                     report);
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
	@DisplayName("roadblocks.yml ships exactly the spec keys and parses with an empty report to the in-code default")
	void roadblocksYml_keysAndDefault() throws IOException {
		ConfigReport report = new ConfigReport();
		NodeReader   file   = root(resource("copsncrooks/roadblocks.yml"), report);

		assertEquals(Set.of("Enabled", "Min_Stars", "Min_Speed", "Distance_Ahead", "Max_Distance_Ahead", "Search_Step", "Width", "Barrier_Material",
		                    "Restore_Seconds", "Staff_Cops", "Cooldown_Seconds", "Road_Materials", "Spike"),
		             keys(file, "Roadblock"));
		assertEquals(Set.of("Min_Stars", "Distance_Ahead", "Max_Distance_Ahead", "Search_Step", "Width", "Material", "Speed_Multiplier", "Durability_Cost",
		                    "Restore_Seconds"), keys(file, "Roadblock", "Spike"));

		assertEquals(RoadblockSettings.DEFAULT, RoadblockSettings.parse(file));
		assertEquals(List.of("BLACK_CONCRETE", "GRAY_CONCRETE", "STONE", "ANDESITE", "POLISHED_ANDESITE", "COBBLESTONE",
		                     "STONE_BRICKS", "GRAVEL", "DIRT_PATH"), RoadblockSettings.parse(file).roadMaterials());
		assertTrue(report.isEmpty(), () -> "bundled roadblocks.yml has issues: " + report.issues());
	}

	@Test
	@DisplayName("roadblocks.yml uses block style only, no section sign, a comment line above every key")
	void blockStyleAndCommented() throws IOException {
		String       yaml  = resource("copsncrooks/roadblocks.yml");
		List<String> lines = yaml.lines().toList();

		assertTrue(lines.stream().noneMatch(line -> !line.stripLeading().startsWith("#") && line.contains(": {")
		                                            && !line.contains("{}")), "uses a flow-style map");
		assertFalse(yaml.contains("§"), "carries a literal section sign");

		List<String> undocumented = new ArrayList<>();
		for (int i = 0; i < lines.size(); i++) {
			String line = lines.get(i);
			if (!line.matches("\\s*[A-Z][A-Za-z0-9_]*:.*")) continue;
			if (i == 0 || !lines.get(i - 1).strip().startsWith("#")) {
				undocumented.add(line.strip());
			}
		}
		assertTrue(undocumented.isEmpty(), "no comment above " + undocumented);
	}

	@Test
	@DisplayName("the file is registered (FILES) so the module jar ships it and the loader finds it")
	void registeredInFiles() {
		assertTrue(List.of(CopsNCrooksYamlConfig.FILES).contains("roadblocks"));
	}
}

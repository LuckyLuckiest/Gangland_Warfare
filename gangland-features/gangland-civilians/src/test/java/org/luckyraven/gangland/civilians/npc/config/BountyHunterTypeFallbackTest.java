package org.luckyraven.gangland.civilians.npc.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.persistence.config.ConfigDocument;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.StringReader;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.22.0 hunters migration note: a server that kept its old {@code civilians.yml} has no {@code Types.bounty_hunter};
 * the loader then falls back to an in-code type (hostile, Faction bounty_hunter, 0 XP, no items) so the posse still
 * works; a file that DOES define the type keeps its own definition.
 */
@DisplayName("civilians.yml without Types.bounty_hunter - in-code fallback (0.22.0)")
class BountyHunterTypeFallbackTest {

	private static CiviliansConfig parse(String yaml) {
		ConfigReport   report   = new ConfigReport();
		ConfigDocument document = new ConfigParser().parse(Path.of("civilians.yml"), new StringReader(yaml), report);
		return new YamlCiviliansConfigProvider(NodeReader.of(document.root(), report), report, true, 20, null).getConfig();
	}

	@Test
	@DisplayName("an old file with other types gets the built-in bounty_hunter type")
	void missingTypeFallsBack() {
		CiviliansConfig    config = parse("Types:\n   pedestrian:\n      Display_Name: \"&7Pedestrian\"\n");
		CivilianTypeConfig type   = config.types().get("bounty_hunter");

		assertNotNull(type, "no in-code bounty_hunter fallback");
		assertTrue(type.hostile());
		assertEquals("bounty_hunter", type.faction());
		assertEquals(0.0, type.drops().experience());
		assertTrue(type.drops().itemEntries().isEmpty());
		assertTrue(config.types().containsKey("pedestrian"), "the file's own types are kept");
	}

	@Test
	@DisplayName("an old file with no Types block at all still gets the fallback")
	void noTypesBlockStillFallsBack() {
		assertNotNull(parse("Groups:\n   none:\n      Display_Name: x\n").types().get("bounty_hunter"));
	}

	@Test
	@DisplayName("a file that defines bounty_hunter keeps its own definition")
	void definedTypeWins() {
		CiviliansConfig config = parse("Types:\n   bounty_hunter:\n      Display_Name: \"&6Custom\"\n      Health: 99.0\n"
		                               + "      Hostile: true\n      Faction: bounty_hunter\n");

		assertEquals(99.0, config.types().get("bounty_hunter").health());
		assertEquals("&6Custom", config.types().get("bounty_hunter").displayName());
	}
}

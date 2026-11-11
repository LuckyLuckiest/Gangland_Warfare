package org.luckyraven.gangland.civilians.npc.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.persistence.config.ConfigDocument;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.22.0 hunters lane (P-HUNT-7, owner brief): the shipped {@code npc/civilians.yml} carries the {@code bounty_hunter}
 * type: hostile, Faction bounty_hunter, a one-entry weapon pool, 0 XP, no items, never a street or group spawn, and it
 * does not wander off the walk to the tip.
 */
@DisplayName("Bundled civilians.yml - bounty_hunter type (0.22.0)")
class BundledBountyHunterTypeTest {

	private static String yaml() throws IOException {
		try (InputStream in = BundledBountyHunterTypeTest.class.getClassLoader().getResourceAsStream("npc/civilians.yml")) {
			assertNotNull(in, "npc/civilians.yml is not in the module jar");
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static CivilianTypeConfig hunter(String yaml, ConfigReport report) {
		ConfigDocument document = new ConfigParser().parse(Path.of("civilians.yml"), new StringReader(yaml), report);
		CiviliansConfig config = new YamlCiviliansConfigProvider(NodeReader.of(document.root(), report), report, true,
		                                                         20, null).getConfig();
		return config.types().get("bounty_hunter");
	}

	@Test
	@DisplayName("the type exists: hostile, Faction bounty_hunter, combat on, one weapon, 0 XP, no item drops, no wandering")
	void typeShape() throws IOException {
		ConfigReport       report = new ConfigReport();
		CivilianTypeConfig type   = hunter(yaml(), report);

		assertNotNull(type, "Types.bounty_hunter is missing from npc/civilians.yml");
		assertTrue(type.hostile());
		assertEquals("bounty_hunter", type.faction());
		assertEquals(1, type.weaponNamePool().size() + type.weaponPool().size(), "a one-entry Weapon_Pool");
		assertEquals(0.0, type.drops().experience());
		assertTrue(type.drops().itemEntries().isEmpty(), "no item drops");
		assertTrue(type.ai().combatEnabled());
		assertTrue(!type.ai().wanderEnabled(), "a wandering hunter would drift off the walk to the tip");
		assertTrue(report.issues().stream().noneMatch(issue -> issue.path() != null && issue.path().contains("bounty_hunter")),
		           () -> "bounty_hunter keys left unread or invalid: " + report.issues());
	}

	@Test
	@DisplayName("the type is mentioned only inside Types: no Groups member, no Spawn or Spawner_Proximity entry")
	void noSpawnerEntry() throws IOException {
		String yaml  = yaml();
		int    types = yaml.indexOf("\nTypes:");
		int    groups = yaml.indexOf("\nGroups:");
		assertTrue(types > 0 && groups > types);

		assertTrue(yaml.substring(0, types).indexOf("bounty_hunter") < 0, "named before Types:");
		assertTrue(yaml.substring(groups).indexOf("bounty_hunter") < 0, "named in Groups: or later");
	}
}

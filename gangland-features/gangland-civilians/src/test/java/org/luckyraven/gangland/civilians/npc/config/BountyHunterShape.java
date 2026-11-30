package org.luckyraven.gangland.civilians.npc.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 0.22.0: the one shape the shipped bounty_hunter type and the in-code fallback type must both have. */
final class BountyHunterShape {

	private BountyHunterShape() {
	}

	/** Hostile, Faction bounty_hunter, ONE weapon, combat on, no wandering, 0 XP, no item drops. */
	static void assertShape(CivilianTypeConfig type) {
		assertNotNull(type, "no bounty_hunter type");
		assertTrue(type.hostile(), "not hostile");
		assertEquals("bounty_hunter", type.faction());
		assertEquals(1, type.weaponNamePool().size() + type.weaponPool().size(), "a one-entry Weapon_Pool");
		assertEquals(0.0, type.drops().experience());
		assertTrue(type.drops().itemEntries().isEmpty(), "no item drops");
		assertTrue(type.ai().combatEnabled(), "combat must be on, an unarmed or combat-off hunter does nothing");
		assertFalse(type.ai().wanderEnabled(), "a wandering hunter would drift off the walk to the tip");
	}
}

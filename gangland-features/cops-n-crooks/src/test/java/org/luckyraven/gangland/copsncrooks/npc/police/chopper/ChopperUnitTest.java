package org.luckyraven.gangland.copsncrooks.npc.police.chopper;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.config.ChopperSettings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * {@link ChopperUnit} (0.23.0 P-CH-5, P-CH-6): the pure slot state, health lost to weapon damage down to a single down event, the 30 s
 * shoot-down cooldown that a lost body does not get, and the position-line clock.
 */
@DisplayName("ChopperUnit")
class ChopperUnitTest {

	private static final long COOLDOWN = 30_000L;

	private final ChopperBody body = mock(ChopperBody.class);

	private ChopperUnit launched(double health) {
		ChopperUnit unit = new ChopperUnit(1);
		unit.launch(body, type(health), 0L);
		return unit;
	}

	private static ChopperSettings.Type type(double health) {
		return new ChopperSettings.Type("heavy", null, health, "Air Two", 9.0, 25.0, 12.0, 30.0, 32.0);
	}

	@Test
	@DisplayName("a launch gives the slot its type, and the type's health; the type outlives the body (the last radio lines name it)")
	void launch_remembersTheType() {
		ChopperUnit unit = launched(250.0);

		assertEquals(type(250.0), unit.type());
		assertEquals(250.0, unit.health());
		unit.free();
		assertEquals("Air Two", unit.type().callsign());
	}

	@Test
	@DisplayName("a fresh slot is empty and can launch")
	void freshSlot_isEmptyAndLaunchable() {
		ChopperUnit unit = new ChopperUnit(2);

		assertEquals(2, unit.slot());
		assertNull(unit.body());
		assertTrue(unit.canLaunch(0L));
		assertFalse(unit.crashing());
	}

	@Test
	@DisplayName("health 30: damages of 10 and 15 leave 5, a hit of 7 downs it once at -2, later hits are ignored")
	void damageToZero_downOnce() {
		ChopperUnit unit = launched(30.0);

		assertSame(body, unit.body());
		assertEquals(30.0, unit.health());
		assertFalse(unit.hit(10.0, 1_000L, COOLDOWN));
		assertFalse(unit.hit(15.0, 2_000L, COOLDOWN));
		assertEquals(5.0, unit.health());
		assertFalse(unit.crashing());

		assertTrue(unit.hit(7.0, 3_000L, COOLDOWN));
		assertEquals(-2.0, unit.health());
		assertTrue(unit.crashing());
		assertEquals(3_000L, unit.crashStartedAt());

		assertFalse(unit.hit(7.0, 4_000L, COOLDOWN));
		assertEquals(-2.0, unit.health());
		assertEquals(3_000L, unit.crashStartedAt());
		assertEquals(3_000L + COOLDOWN, unit.cooldownUntil());
	}

	@Test
	@DisplayName("a hit that takes health exactly to 0 downs it")
	void exactlyZero_downs() {
		ChopperUnit unit = launched(9.0);

		assertTrue(unit.hit(9.0, 1_000L, COOLDOWN));
		assertEquals(0.0, unit.health());
	}

	@Test
	@DisplayName("zero, negative and NaN damage do nothing")
	void nonPositiveDamage_ignored() {
		ChopperUnit unit = launched(5.0);

		assertFalse(unit.hit(0.0, 1_000L, COOLDOWN));
		assertFalse(unit.hit(-3.0, 1_000L, COOLDOWN));
		assertFalse(unit.hit(Double.NaN, 1_000L, COOLDOWN));
		assertEquals(5.0, unit.health());
	}

	@Test
	@DisplayName("an empty slot ignores a hit")
	void emptySlot_ignoresHit() {
		ChopperUnit unit = new ChopperUnit(1);

		assertFalse(unit.hit(1.0, 1_000L, COOLDOWN));
		assertTrue(unit.canLaunch(1_000L));
	}

	@Test
	@DisplayName("down at t: no relaunch until t + 30000, even once the body is freed")
	void cooldownBlocksRelaunch() {
		ChopperUnit unit = launched(1.0);
		assertTrue(unit.hit(1.0, 10_000L, COOLDOWN));

		assertFalse(unit.canLaunch(10_000L));
		unit.free();
		assertNull(unit.body());
		assertFalse(unit.crashing());
		assertFalse(unit.canLaunch(10_000L + COOLDOWN - 1));
		assertTrue(unit.canLaunch(10_000L + COOLDOWN));
	}

	@Test
	@DisplayName("a body lost without a shoot-down frees the slot at once (P-CH-6)")
	void lostFreesWithoutCooldown() {
		ChopperUnit unit = launched(100.0);
		unit.hit(1.0, 1_000L, COOLDOWN);

		unit.free();

		assertTrue(unit.canLaunch(1_001L));
	}

	@Test
	@DisplayName("a live body blocks a second launch into the same slot")
	void liveBody_blocksLaunch() {
		ChopperUnit unit = launched(100.0);

		assertFalse(unit.canLaunch(1_000_000L));
	}

	@Test
	@DisplayName("posLineDue is true once per 5 s after the launch time")
	void posLineDue_everyFiveSeconds() {
		ChopperUnit unit = launched(100.0);

		assertFalse(unit.posLineDue(1_000L));
		assertFalse(unit.posLineDue(4_999L));
		assertTrue(unit.posLineDue(5_000L));
		assertFalse(unit.posLineDue(6_000L));
		assertTrue(unit.posLineDue(10_000L));
	}
}

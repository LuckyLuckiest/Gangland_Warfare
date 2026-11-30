package org.luckyraven.gangland.copsncrooks.npc.police.chopper;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * {@link ChopperUnit} (0.23.0 P-CH-5, P-CH-6): the pure slot state, hit points to a single down event, the 30 s
 * shoot-down cooldown that a lost body does not get, and the position-line clock.
 */
@DisplayName("ChopperUnit")
class ChopperUnitTest {

	private static final long COOLDOWN = 30_000L;

	private final ChopperBody body = mock(ChopperBody.class);

	private ChopperUnit launched(int hp) {
		ChopperUnit unit = new ChopperUnit(1);
		unit.launch(body, hp, 0L);
		return unit;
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
	@DisplayName("hp 3: two hits do not down it, the third does once, later hits are ignored")
	void hitsToZero_downOnce() {
		ChopperUnit unit = launched(3);

		assertSame(body, unit.body());
		assertEquals(3, unit.hp());
		assertFalse(unit.hit(1_000L, COOLDOWN));
		assertFalse(unit.hit(2_000L, COOLDOWN));
		assertEquals(1, unit.hp());
		assertFalse(unit.crashing());

		assertTrue(unit.hit(3_000L, COOLDOWN));
		assertEquals(0, unit.hp());
		assertTrue(unit.crashing());
		assertEquals(3_000L, unit.crashStartedAt());

		assertFalse(unit.hit(4_000L, COOLDOWN));
		assertEquals(0, unit.hp());
		assertEquals(3_000L, unit.crashStartedAt());
		assertEquals(3_000L + COOLDOWN, unit.cooldownUntil());
	}

	@Test
	@DisplayName("an empty slot ignores a hit")
	void emptySlot_ignoresHit() {
		ChopperUnit unit = new ChopperUnit(1);

		assertFalse(unit.hit(1_000L, COOLDOWN));
		assertTrue(unit.canLaunch(1_000L));
	}

	@Test
	@DisplayName("down at t: no relaunch until t + 30000, even once the body is freed")
	void cooldownBlocksRelaunch() {
		ChopperUnit unit = launched(1);
		assertTrue(unit.hit(10_000L, COOLDOWN));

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
		ChopperUnit unit = launched(15);
		unit.hit(1_000L, COOLDOWN);

		unit.free();

		assertTrue(unit.canLaunch(1_001L));
	}

	@Test
	@DisplayName("a live body blocks a second launch into the same slot")
	void liveBody_blocksLaunch() {
		ChopperUnit unit = launched(15);

		assertFalse(unit.canLaunch(1_000_000L));
	}

	@Test
	@DisplayName("posLineDue is true once per 5 s after the launch time")
	void posLineDue_everyFiveSeconds() {
		ChopperUnit unit = launched(15);

		assertFalse(unit.posLineDue(1_000L));
		assertFalse(unit.posLineDue(4_999L));
		assertTrue(unit.posLineDue(5_000L));
		assertFalse(unit.posLineDue(6_000L));
		assertTrue(unit.posLineDue(10_000L));
	}
}

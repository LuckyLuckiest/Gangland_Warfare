package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Pre-gate r13 delta-review minors m1, m2 and m4 (dog half), council C-107. */
class K9ControllerPreGateTest {

	private K9Fixture fx;

	@BeforeEach
	void setUp() {
		fx = new K9Fixture();
	}

	@Test
	@DisplayName("m1 track, dog in another world than handler and target, trail head near the target: no exception, the dog still aims at the sample")
	void trackAimGuard_dogInOtherWorld_doesNotThrow() {
		fx.sendTrack();
		K9Dog dog = fx.dog();
		fx.moveTarget(36);
		when(fx.dogBody().getLocation()).thenReturn(new Location(fx.otherWorld, 0, 64, 0));
		clearInvocations(dog);

		assertDoesNotThrow(() -> fx.tick());

		verify(dog, atLeastOnce()).navigateTo(org.mockito.ArgumentMatchers.argThat((Location l) -> l.getX() == 31.0));
	}

	@Test
	@DisplayName("m2 heel, the dog comes near its handler: the stuck fires and the still count are cleared")
	void heelNear_resetsStuckCounters() {
		K9Unit unit = fx.spawnPair();
		Location here = fx.at(0);
		unit.observe(here);
		unit.observe(here);
		assertTrue(unit.stuck(true, 0.1, 1));
		assertEquals(1, unit.stuckFires());

		fx.tick();

		assertEquals(0, unit.stuckFires());
	}

	@Test
	@DisplayName("m2 attack, a stale stuck-fire count from before the send is cleared by the attack tick")
	void attackTick_resetsStuckCounters() {
		K9Unit unit = fx.sendAttack();
		Location here = fx.at(0);
		unit.observe(here);
		unit.observe(here);
		assertTrue(unit.stuck(true, 0.1, 1));
		assertEquals(1, unit.stuckFires());
		when(fx.dog().canSee(any(LivingEntity.class), anyDouble())).thenReturn(true);

		fx.tick();

		assertEquals(0, unit.stuckFires());
	}

	@Test
	@DisplayName("m4 attack, dog blind, no squad last-known: it walks to where the target was when the dog was sent, not to where he is now")
	void blindDog_noLastKnown_walksToSendSpot() {
		fx.sendAttack();
		K9Dog dog = fx.dog();
		when(dog.canSee(any(LivingEntity.class), anyDouble())).thenReturn(false);
		when(fx.squad.lastKnownLocation()).thenReturn(null);
		fx.moveTarget(20);
		clearInvocations(dog);

		fx.tick();

		verify(dog, atLeastOnce()).navigateTo(fx.at(10));
	}

	@Test
	@DisplayName("m4 attack, dog blind, squad last-known present: the squad spot still wins over the send spot")
	void blindDog_lastKnown_beatsSendSpot() {
		fx.sendAttack();
		K9Dog dog = fx.dog();
		when(dog.canSee(any(LivingEntity.class), anyDouble())).thenReturn(false);
		Location lastKnown = new Location(fx.world, 17, 64, 3);
		when(fx.squad.lastKnownLocation()).thenReturn(lastKnown);
		fx.moveTarget(20);
		clearInvocations(dog);

		fx.tick();

		verify(dog, atLeastOnce()).navigateTo(lastKnown);
	}
}

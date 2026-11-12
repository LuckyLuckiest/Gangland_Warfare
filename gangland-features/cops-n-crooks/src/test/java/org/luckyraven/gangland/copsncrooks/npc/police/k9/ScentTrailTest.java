package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/** P-K9-3 (OB-1 c): the scent ring buffer, one sample per second, broken by water and a world change (D-23-24). */
@DisplayName("ScentTrail - one sample per second, ring buffer, water and world change break the scent")
class ScentTrailTest {

	private static final long T0 = 10_000L;

	private World world;
	private World otherWorld;

	@BeforeEach
	void setUp() {
		world      = mock(World.class);
		otherWorld = mock(World.class);
	}

	private Location at(double x) {
		return new Location(world, x, 64, 0);
	}

	@Test
	@DisplayName("P-K9-3 two samples 999 ms apart -> one kept; 1000 ms apart -> both")
	void ignoresSamplesUnder1s() {
		ScentTrail trail = new ScentTrail(60);

		trail.sample(at(1), false, T0);
		trail.sample(at(2), false, T0 + 999);
		assertEquals(1, trail.size());

		trail.sample(at(3), false, T0 + 1000);
		assertEquals(2, trail.size());
	}

	@Test
	@DisplayName("P-K9-3 seconds=5 and 7 samples -> 5 kept, the two oldest dropped")
	void capacityDropsOldest() {
		ScentTrail trail = new ScentTrail(5);

		for (int i = 0; i < 7; i++) {
			trail.sample(at(i), false, T0 + i * 1000L);
		}

		assertEquals(5, trail.size());
		ScentTrail.Scent first = trail.after(0);
		assertNotNull(first);
		assertEquals(T0 + 2000, first.time(), "samples 0 and 1 dropped, the oldest kept is sample 2");
	}

	@Test
	@DisplayName("P-K9-3 a sample taken in water empties the trail and is not recorded")
	void waterClears() {
		ScentTrail trail = new ScentTrail(60);
		trail.sample(at(1), false, T0);
		trail.sample(at(2), false, T0 + 1000);

		trail.sample(at(3), true, T0 + 2000);

		assertTrue(trail.isEmpty());
		assertEquals(0, trail.size());
	}

	@Test
	@DisplayName("P-K9-3 a sample in another world clears the trail: only the new sample is kept")
	void worldChangeClears() {
		ScentTrail trail = new ScentTrail(60);
		trail.sample(at(1), false, T0);
		trail.sample(at(2), false, T0 + 1000);

		Location elsewhere = new Location(otherWorld, 5, 64, 5);
		trail.sample(elsewhere, false, T0 + 2000);

		assertEquals(1, trail.size());
		ScentTrail.Scent only = trail.latest();
		assertNotNull(only);
		assertEquals(T0 + 2000, only.time());
		assertEquals(otherWorld, only.at().getWorld());
		assertNull(trail.after(T0 + 500), "D-23-24: a cursor older than the world change finds no scent");
	}

	@Test
	@DisplayName("P-K9-3 after(t) is the next sample newer than t; after(last) and an empty trail give null")
	void after_returnsFirstNewer_nullAtEnd() {
		ScentTrail trail = new ScentTrail(60);
		assertNull(trail.after(0), "empty trail");
		trail.sample(at(1), false, T0);
		trail.sample(at(2), false, T0 + 1000);
		trail.sample(at(3), false, T0 + 2000);

		assertEquals(T0, trail.after(T0 - 1).time());
		assertEquals(T0 + 1000, trail.after(T0).time());
		assertEquals(T0 + 2000, trail.after(T0 + 1000).time());
		assertNull(trail.after(T0 + 2000));
	}

	@Test
	@DisplayName("P-K9-3 water breaks the trail: a cursor from before the water gets null, one from after it the post-water sample (D-23-24)")
	void waterBreaksTrailForOldCursor() {
		ScentTrail trail = new ScentTrail(60);
		trail.sample(at(1), false, T0);
		trail.sample(at(2), false, T0 + 1000);
		trail.sample(at(3), false, T0 + 2000);
		trail.sample(at(4), true, T0 + 3000);
		trail.sample(at(5), false, T0 + 4000);
		trail.sample(at(6), false, T0 + 5000);

		assertNull(trail.after(T0 + 1500), "cursor before the water: scent lost");
		assertNull(trail.after(T0 + 2999), "cursor just before the water: scent lost");
		ScentTrail.Scent next = trail.after(T0 + 3000);
		assertNotNull(next, "cursor at/after the water: the fresh trail");
		assertEquals(T0 + 4000, next.time());
	}

	@Test
	@DisplayName("P-K9-3 clear() empties the trail")
	void clearEmpties() {
		ScentTrail trail = new ScentTrail(60);
		trail.sample(at(1), false, T0);

		trail.clear();

		assertTrue(trail.isEmpty());
		assertFalse(trail.size() > 0);
		assertNull(trail.latest());
	}
}

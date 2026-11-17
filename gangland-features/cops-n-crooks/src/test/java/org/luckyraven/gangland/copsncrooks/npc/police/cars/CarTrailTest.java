package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** CarTrail (design 4.2, 14 #1 #7 #8 #10): pure, times are passed in. */
class CarTrailTest {

	private static final long MAX  = Long.MAX_VALUE;
	private static final long BASE = 1000L;

	private World    world;
	private World    elsewhere;
	private CarTrail trail;

	@BeforeEach
	void setUp() {
		world = mock(World.class);
		elsewhere = mock(World.class);
		trail = new CarTrail();
	}

	private Location at(double x) {
		return new Location(world, x, 64, 0);
	}

	/** n points 4 blocks apart at x = 0, 4, 8 ...; point i has time BASE + i * 100. */
	private void fill(int n) {
		for (int i = 0; i < n; i++) {
			trail.sample(at(i * 4.0), time(i));
		}
	}

	private static long time(int i) {
		return BASE + i * 100L;
	}

	@Test
	void sampleWithinStep_notKept() {
		trail.sample(at(0), BASE);
		trail.sample(at(2.0), BASE + 100);
		assertEquals(1, trail.path(0, MAX, 10).size());
		assertEquals(BASE, trail.head().time());
		assertEquals(0, trail.head().at().getX(), 1e-9);
		trail.sample(at(3.0), BASE + 200);
		assertEquals(2, trail.path(0, MAX, 10).size());
	}

	@Test
	void sampleMeasuresFromNewestKeptPoint_notFromLastSample() {
		trail.sample(at(0), BASE);
		trail.sample(at(2.0), BASE + 100);
		trail.sample(at(4.0), BASE + 200);
		assertEquals(2, trail.path(0, MAX, 10).size(), "4.0 is 4 from the kept 0, even though 2 from the dropped 2.0");
	}

	@Test
	void ringOverflow_dropsOldest() {
		for (int i = 0; i < 130; i++) {
			trail.sample(at(i * 4.0), time(i));
		}
		List<Location> all = trail.path(0, MAX, 200);
		assertEquals(CarTrail.SIZE, all.size());
		assertEquals(2 * 4.0, all.get(0).getX(), 1e-9, "points 0 and 1 are gone, point 2 is the oldest");
		assertEquals(0, trail.path(0, time(1), 200).size(), "the first two times are gone");
		assertEquals(129 * 4.0, trail.head().at().getX(), 1e-9);
	}

	@Test
	void worldChange_clears() {
		fill(5);
		trail.sample(new Location(elsewhere, 50, 64, 0), BASE + 9000);
		List<Location> all = trail.path(0, MAX, 10);
		assertEquals(1, all.size());
		assertSame(elsewhere, all.get(0).getWorld());
		assertEquals(BASE + 9000, trail.lastAt());
	}

	@Test
	void lastAt_advancesOnDroppedSamples() {
		for (int step = 0; step <= 50; step++) {
			long now = BASE + step * 200L;
			trail.sample(at(step * 0.2), now);
			assertEquals(now, trail.lastAt(), "lastAt is the newest sample() call, kept or dropped (design 14 #7)");
			assertTrue(now - trail.lastAt() <= 200);
		}
		assertTrue(trail.path(0, MAX, 100).size() <= 5, "1 block/s for 10 s keeps a point only every 3 s");
	}

	@Test
	void lastAt_staleAfter2001() {
		trail.sample(at(0), BASE);
		assertTrue(BASE + 2001 - trail.lastAt() > 2000);
		assertFalse(BASE + 2000 - trail.lastAt() > 2000);
	}

	@Test
	void lastAt_zeroWhenEmptyAndAfterClear() {
		assertEquals(0, trail.lastAt());
		assertNull(trail.head());
		fill(3);
		assertEquals(time(2), trail.lastAt());
		trail.clear();
		assertEquals(0, trail.lastAt());
		assertNull(trail.head());
		assertTrue(trail.path(0, MAX, 10).isEmpty());
	}

	@Test
	void path_boundsAndMax() {
		fill(10);
		List<Location> p = trail.path(time(2), time(6), 100);
		assertEquals(4, p.size(), "times in (time2, time6]: 3, 4, 5, 6");
		assertEquals(3 * 4.0, p.get(0).getX(), 1e-9);
		assertEquals(6 * 4.0, p.get(3).getX(), 1e-9);
		List<Location> capped = trail.path(time(2), time(6), 2);
		assertEquals(2, capped.size());
		assertEquals(3 * 4.0, capped.get(0).getX(), 1e-9, "oldest first");
		assertTrue(trail.path(time(9), MAX, 10).isEmpty());
		assertTrue(trail.path(0, MAX, 0).isEmpty());
	}

	@Test
	void progress_nearestCandidate() {
		fill(20);
		assertEquals(time(5), trail.progress(time(2), at(5 * 4.0 + 0.5), 16));
	}

	@Test
	void progress_neverBackwards() {
		fill(20);
		assertEquals(time(10), trail.progress(time(10), at(3 * 4.0), 16), "the car is nearest an older point: the cursor stays");
	}

	@Test
	void progress_cursorIsCandidate() {
		fill(10);
		long cursor = time(8);
		Location car = at(33);
		for (int refresh = 0; refresh < 5; refresh++) {
			assertEquals(cursor, trail.progress(cursor, car, 16), "the cursor point stays while it is nearest (design 14 #1), refresh " + refresh);
			assertFalse(trail.path(cursor, MAX, 16).isEmpty(), "path is non-empty at refresh " + refresh);
			trail.sample(at((10 + refresh) * 4.0), time(10 + refresh));
		}
	}

	@Test
	void progress_windowLimitsTheLookahead() {
		fill(20);
		assertEquals(time(5), trail.progress(time(2), at(10 * 4.0), 3), "window 3 = points 3, 4, 5 after the cursor 2; 5 is the nearest of them");
	}

	@Test
	void progress_tieKeepsEarlier() {
		trail.sample(at(0), BASE);
		trail.sample(at(4), BASE + 100);
		assertEquals(BASE, trail.progress(BASE, at(2), 16));
		assertEquals(BASE, trail.progress(BASE - 1, at(2), 16));
	}

	@Test
	void progress_emptyOrNoCandidate() {
		assertEquals(500, trail.progress(500, at(0), 16));
		fill(5);
		assertEquals(time(4) + 1000, trail.progress(time(4) + 1000, at(0), 16), "cursor beyond the newest point: nothing to pick");
	}

	@Test
	void progress_otherWorldHasNoCandidate() {
		fill(5);
		Location elsewhere = new Location(this.elsewhere, 4, 64, 0);
		assertEquals(time(1), trail.progress(time(1), elsewhere, 16));
	}

	@Test
	void nearest_sameWorldOnly() {
		assertEquals(0, trail.nearest(at(0)));
		fill(6);
		assertEquals(time(3), trail.nearest(at(3 * 4.0 + 1)));
		assertEquals(0, trail.nearest(new Location(elsewhere, 12, 64, 0)));
	}

	@Test
	void behind_distanceAndPredicate() {
		for (int i = 0; i < 100; i++) {
			trail.sample(at(i * 3.0), time(i));
		}
		Location from = at(99 * 3.0);
		CarTrail.Point p = trail.behind(from, 32, loc -> true);
		assertNotNull(p);
		assertEquals(88 * 3.0, p.at().getX(), 1e-9, "x=264 is 33 back, x=267 only 30");
		assertEquals(time(88), p.time());
		CarTrail.Point skipped = trail.behind(from, 32, loc -> loc.getX() < 264);
		assertNotNull(skipped);
		assertEquals(87 * 3.0, skipped.at().getX(), 1e-9, "a rejected point is skipped");
		assertNull(trail.behind(from, 32, loc -> false));
		assertNull(trail.behind(from, 5000, loc -> true));
		assertNull(trail.behind(new Location(elsewhere, 0, 64, 0), 1, loc -> true), "another world matches nothing");
	}

	@Test
	void ahead_dropsReachedLeading() {
		Location car = at(0);
		List<Location> out = CarTrail.ahead(List.of(at(2.2), at(5), at(8)), car);
		assertEquals(2, out.size());
		assertEquals(5, out.get(0).getX(), 1e-9);
		assertEquals(8, out.get(1).getX(), 1e-9);
		assertTrue(CarTrail.ahead(List.of(at(2.2)), car).isEmpty());
		assertTrue(CarTrail.ahead(List.of(), car).isEmpty());
		assertEquals(3, CarTrail.ahead(List.of(at(5), at(2.0), at(8)), car).size(), "only LEADING points drop");
		assertEquals(2, CarTrail.ahead(List.of(at(1), at(2), at(6), at(7)), car).size(), "every leading point within 3 drops");
	}

	@Test
	void ahead_pointInAnotherWorldIsNotReached() {
		List<Location> in = List.of(new Location(elsewhere, 0, 64, 0));
		assertEquals(1, CarTrail.ahead(in, at(0)).size());
	}

	@Test
	void arrive_isThree() {
		// PIN, green on the skeleton by design (constants): not a red test. Gadget PATH_ARRIVE is pinned to the same 3 (D-231-02).
		assertEquals(3.0, CarTrail.ARRIVE, 0.0);
		assertEquals(3.0, CarTrail.STEP, 0.0);
		assertEquals(128, CarTrail.SIZE);
	}

	@Test
	void nullWorld_neverThrows() {
		Location nowhere1 = new Location(null, 0, 64, 0);
		Location nowhere2 = new Location(null, 5, 64, 0);
		Location nowhere3 = new Location(null, 6, 64, 0);
		assertDoesNotThrow(() -> {
			trail.sample(nowhere1, BASE);
			trail.sample(nowhere2, BASE + 100);
		});
		assertEquals(2, trail.path(0, MAX, 10).size(), "a null world is its own world: 5 apart keeps both");
		assertEquals(BASE + 100, assertDoesNotThrow(() -> trail.nearest(nowhere3)));
		assertEquals(BASE + 100, assertDoesNotThrow(() -> trail.progress(BASE, nowhere3, 16)));
		assertNotNull(assertDoesNotThrow(() -> trail.behind(nowhere3, 5.5, loc -> true)), "the point at 0 is 6 away");
		assertEquals(1, assertDoesNotThrow(() -> CarTrail.ahead(List.of(nowhere1, nowhere2), nowhere1)).size());
		assertDoesNotThrow(() -> trail.sample(at(100), BASE + 200));
		assertEquals(1, trail.path(0, MAX, 10).size(), "null world -> real world is a world change");
		assertEquals(0, assertDoesNotThrow(() -> trail.nearest(nowhere1)));
	}

	@Test
	void clones_inAndOut() {
		Location mine = at(0);
		trail.sample(mine, BASE);
		mine.setX(999);
		assertEquals(0, trail.head().at().getX(), 1e-9, "sample() cloned its argument");
		trail.head().at().setX(777);
		assertEquals(0, trail.head().at().getX(), 1e-9, "head() hands out a copy");
		trail.sample(at(10), BASE + 100);
		List<Location> out = trail.path(0, MAX, 10);
		out.forEach(l -> l.setX(555));
		assertEquals(0, trail.path(0, MAX, 10).get(0).getX(), 1e-9, "path() hands out copies");
		CarTrail.Point p = trail.behind(at(10), 5, loc -> true);
		p.at().setX(444);
		assertEquals(0, trail.behind(at(10), 5, loc -> true).at().getX(), 1e-9, "behind() hands out a copy");
		List<Location> src = new ArrayList<>(List.of(at(8), at(9)));
		List<Location> kept = CarTrail.ahead(src, at(0));
		kept.forEach(l -> l.setX(333));
		assertEquals(8, src.get(0).getX(), 1e-9, "ahead() does not alias its input");
	}

}

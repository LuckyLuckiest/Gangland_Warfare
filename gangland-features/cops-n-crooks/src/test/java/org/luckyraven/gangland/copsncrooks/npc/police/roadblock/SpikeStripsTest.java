package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.world.TempBlockSet;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * 0.22.0 lane roadblocks, P-ROAD-4: the laid strips and the segment test. A strip is the block cells of a temp
 * set (x 140, z -2..2, y 65); a move segment crosses it when it passes within 1 block of a strip block's centre; any
 * car is hit once per strip.
 */
@DisplayName("SpikeStrips - crossing a strip once per car")
class SpikeStripsTest {

	private static final long RESTORE_AT = 61_000L;

	private final UUID car     = UUID.randomUUID();
	private World      world;
	private SpikeStrips strips;

	@BeforeEach
	void setUp() {
		world  = mock(World.class);
		strips = new SpikeStrips();
	}

	private Location at(double x, double z) {
		return new Location(world, x, 65.0, z);
	}

	private TempBlockSet strip(long id, int x, long restoreAt) {
		List<Location> blocks = new ArrayList<>();
		for (int z = -2; z <= 2; z++) {
			blocks.add(new Location(world, x, 65, z));
		}
		return new TempBlockSet(id, "spike", blocks, restoreAt);
	}

	@Test
	@DisplayName("a segment across the strip hits once: the same car again is not hit, another car is")
	void segmentCrossingFiresOnce() {
		strips.add(strip(1, 140, RESTORE_AT));

		assertTrue(strips.hit(car, at(130.5, 0.5), at(150.5, 0.5), 1_000L));
		assertFalse(strips.hit(car, at(130.5, 0.5), at(150.5, 0.5), 1_100L), "same car, same strip");
		assertTrue(strips.hit(UUID.randomUUID(), at(130.5, 0.5), at(150.5, 0.5), 1_200L), "another car");
	}

	@Test
	@DisplayName("a segment beside or short of the strip is no hit")
	void segmentNotCrossing() {
		strips.add(strip(1, 140, RESTORE_AT));

		assertFalse(strips.hit(car, at(130.5, 10.5), at(150.5, 10.5), 1_000L), "ten blocks to the side");
		assertFalse(strips.hit(car, at(120.5, 0.5), at(130.5, 0.5), 1_000L), "stops short of the strip");
		assertTrue(strips.hit(car, at(130.5, 0.5), at(150.5, 0.5), 1_000L), "control: across it");
	}

	@Test
	@DisplayName("the hit radius is 1 block from a strip block's centre: a segment 1.2 blocks past the last block misses, one 0.9 past hits")
	void segmentNearMiss_radius() {
		strips.add(strip(1, 140, RESTORE_AT));
		// the last strip block is at z 2, its centre (140.5, 65.5, 2.5); the segments run along x at y 65.5
		Location missFrom = new Location(world, 130.5, 65.5, 3.7);
		Location missTo   = new Location(world, 150.5, 65.5, 3.7);
		Location hitFrom  = new Location(world, 130.5, 65.5, 3.4);
		Location hitTo    = new Location(world, 150.5, 65.5, 3.4);

		assertFalse(strips.hit(car, missFrom, missTo, 1_000L), "1.2 blocks to the side");
		assertTrue(strips.hit(car, hitFrom, hitTo, 1_000L), "0.9 blocks to the side");
	}

	@Test
	@DisplayName("a segment that ends on the strip (within 1 block of a strip block) counts")
	void segmentEndingOnTheStrip() {
		strips.add(strip(1, 140, RESTORE_AT));

		assertTrue(strips.hit(car, at(135.5, 0.5), at(140.5, 0.5), 1_000L));
	}

	@Test
	@DisplayName("any driver's car is hit, not only the suspect's: a stranger crossing the strip is spiked once")
	void anyCarIsHit() {
		strips.add(strip(1, 140, RESTORE_AT));
		UUID stranger = UUID.randomUUID();

		assertTrue(strips.hit(stranger, at(130.5, 0.5), at(150.5, 0.5), 1_000L));
		assertFalse(strips.hit(stranger, at(130.5, 0.5), at(150.5, 0.5), 1_100L));
	}

	@Test
	@DisplayName("a strip past its restore time is no longer live")
	void expiredStripIgnored() {
		strips.add(strip(1, 140, RESTORE_AT));

		assertFalse(strips.hit(car, at(130.5, 0.5), at(150.5, 0.5), RESTORE_AT));
		assertTrue(strips.hit(car, at(130.5, 0.5), at(150.5, 0.5), RESTORE_AT - 1), "control: just before");
	}

	@Test
	@DisplayName("a move in another world never crosses it")
	void otherWorldIgnored() {
		strips.add(strip(1, 140, RESTORE_AT));
		World nether = mock(World.class);

		assertFalse(strips.hit(car, new Location(nether, 130.5, 65, 0.5), new Location(nether, 150.5, 65, 0.5),
		                       1_000L));
		assertTrue(strips.hit(car, at(130.5, 0.5), at(150.5, 0.5), 1_000L), "control: this world");
	}

	@Test
	@DisplayName("two strips: one move across both hits once and spends both; the same car is clear afterwards")
	void twoStrips_eachSpentOnce() {
		strips.add(strip(1, 140, RESTORE_AT));
		strips.add(strip(2, 145, RESTORE_AT));

		assertTrue(strips.hit(car, at(130.5, 0.5), at(150.5, 0.5), 1_000L));
		assertFalse(strips.hit(car, at(130.5, 0.5), at(150.5, 0.5), 1_100L));
	}

	@Test
	@DisplayName("a car that hit the first strip is still hit by a strip laid later")
	void laterStripHitsAgain() {
		strips.add(strip(1, 140, RESTORE_AT));
		assertTrue(strips.hit(car, at(130.5, 0.5), at(150.5, 0.5), 1_000L));

		strips.add(strip(2, 145, RESTORE_AT));

		assertTrue(strips.hit(car, at(130.5, 0.5), at(150.5, 0.5), 1_100L));
	}

	@Test
	@DisplayName("prune forgets a strip at its restore time and keeps it before")
	void pruneForgetsExpired() {
		strips.add(strip(1, 140, RESTORE_AT));
		strips.add(strip(2, 145, RESTORE_AT + 10_000L));

		assertEquals(2, strips.size());

		strips.prune(RESTORE_AT - 1);
		assertEquals(2, strips.size());

		strips.prune(RESTORE_AT);
		assertEquals(1, strips.size());

		strips.prune(RESTORE_AT + 10_000L);
		assertEquals(0, strips.size());
	}
}

package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 0.23.1 pre-gate T-1135 (acceptance round 7 B2) and m1: a car left standing by a dead cop (freed) is an obstacle that
 * the spawn clearance and the follow trim must see. Scene (see {@link PoliceCarFixture}): spawn spot x=27, trail points
 * every 3 blocks to x=60, a car at x=27 may follow points up to x=45. A freed car with a live player in it is skipped.
 */
@DisplayName("PoliceCarUnits freed cars as obstacles (T-1135) and the tie-break on a looping trail (m1)")
class PoliceCarUnitsFreedTest {

	private static final double FOLLOW_GAP = 6.0;

	private PoliceCarFixture fx;

	@BeforeEach
	void setUp() {
		fx = new PoliceCarFixture();
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	private static double gap(Location a, Location b) {
		double dx = a.getX() - b.getX();
		double dy = a.getY() - b.getY();
		double dz = a.getZ() - b.getZ();
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/** The first car of the chase, its cop dead: freed, standing on the spawn spot x=27. A second cop (11) is ready. */
	private Entity freedCar() {
		fx.cop(11, CopState.PURSUING);
		Entity freed = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		return freed;
	}

	private PoliceCarFixture.Steer lastSteerOf(Entity car) {
		PoliceCarFixture.Steer found = null;
		for (PoliceCarFixture.Steer s : fx.steers) {
			if (s.car() == car) {
				found = s;
			}
		}
		assertTrue(found != null, "the car was steered");
		return found;
	}

	private static double lastX(List<Location> path) {
		return path.get(path.size() - 1).getX();
	}

	/** A driven car B (cop 11, x=27) behind a car A (cop 10) that stands at x=39; A then dies and is freed at x=39. */
	private Entity[] freedAheadOfDrivenCar() {
		fx.cop(11, CopState.PURSUING);
		Entity a = fx.convert();
		fx.carTo(a, 39);
		fx.tick();
		assertEquals(2, fx.carsMade.size(), "scene: the second car spawned 12 blocks behind the first");
		fx.units.onDriverDeath(fx.rider());
		fx.steers.clear();
		return new Entity[] {a, fx.car()};
	}

	// ------------------------------------------------------------------ convert()

	@Test
	@DisplayName("spawn_freedCarTwoFromSpot_refused: a freed car 2 blocks from the spawn spot blocks the conversion (5-t3)")
	void spawn_freedCarTwoFromSpot_refused() {
		Entity freed = freedCar();
		fx.carTo(freed, 29);
		fx.tick();
		assertEquals(1, fx.spawnCalls.size());
	}

	@Test
	@DisplayName("spawn_freedCarOnTheStretchAhead_refused: a freed car 7 to 12 ahead of the spot, on the trail, blocks the conversion (5h)")
	void spawn_freedCarOnTheStretchAhead_refused() {
		for (double x : new double[] {34, 36, 39}) {
			tearDown();
			setUp();
			Entity freed = freedCar();
			fx.carTo(freed, x);
			fx.tick();
			assertEquals(1, fx.spawnCalls.size(), "freed car at x=" + x);
		}
	}

	@Test
	@DisplayName("spawn_freedCarBehindSpotOrOffTheTrail_allowed: a freed car behind the spot, or more than 6 off every trail point, does not block")
	void spawn_freedCarBehindSpotOrOffTheTrail_allowed() {
		Entity freed = freedCar();
		fx.carTo(freed, 15);
		fx.tick();
		assertEquals(2, fx.spawnCalls.size(), "behind the spot");

		tearDown();
		setUp();
		freed = freedCar();
		fx.carAt.get(freed)[0] = new Location(fx.world, 40, 64, 20);
		fx.tick();
		assertEquals(2, fx.spawnCalls.size(), "20 blocks beside the trail");
	}

	@Test
	@DisplayName("spawn_afterTheSpotPassedTheFreedCar_spawns: refused while the spot is behind a freed car, spawned once it has passed")
	void spawn_afterTheSpotPassedTheFreedCar_spawns() {
		Entity freed = freedCar();
		fx.carTo(freed, 36);
		fx.tick();
		assertEquals(1, fx.spawnCalls.size(), "the spot (27) is 9 behind the freed car");

		fx.driveTo(80, 200);
		fx.tick();
		assertEquals(2, fx.spawnCalls.size(), "the spot (about 48) is past the freed car");
	}

	@Test
	@DisplayName("spawn_freedCarInvalid_ignored: a freed car that is no longer valid does not block, nothing throws")
	void spawn_freedCarInvalid_ignored() {
		Entity freed = freedCar();
		fx.carTo(freed, 29);
		fx.carValid.get(freed).set(false);
		assertDoesNotThrow(fx::tick);
		assertEquals(2, fx.spawnCalls.size());
	}

	@Test
	@DisplayName("spawn_freedCarInOtherWorld_ignored: a freed car in another world does not block, nothing throws")
	void spawn_freedCarInOtherWorld_ignored() {
		Entity freed = freedCar();
		fx.carAt.get(freed)[0] = new Location(mock(World.class), 29, 64, 0);
		assertDoesNotThrow(fx::tick);
		assertEquals(2, fx.spawnCalls.size());
	}

	@Test
	@DisplayName("spawn_freedCarInNoWorld_ignored: a freed car standing in no world does not block, nothing throws")
	void spawn_freedCarInNoWorld_ignored() {
		Entity freed = freedCar();
		fx.carToNullWorld(freed);
		assertDoesNotThrow(fx::tick);
		assertEquals(2, fx.spawnCalls.size());
	}

	@Test
	@DisplayName("spawn_freedCarWithLivePlayerInIt_ignoredBeforeAnySweep: a thief seated in a freed car makes it no obstacle at once")
	void spawn_freedCarWithLivePlayerInIt_ignoredBeforeAnySweep() {
		Entity freed = freedCar();
		fx.carTo(freed, 29);
		fx.passengers(freed, fx.thief("Thief"));
		fx.tick();
		assertEquals(2, fx.spawnCalls.size());
	}

	// ------------------------------------------------------------------ behindOtherCars()

	@Test
	@DisplayName("follow_pathStopsShortOfFreedCar: a DRIVEN car steer path has no point within 6 of a freed car, is not empty, and no parked bail")
	void follow_pathStopsShortOfFreedCar() {
		Entity[] cars = freedAheadOfDrivenCar();
		fx.tick();

		List<Location> path = lastSteerOf(cars[1]).path();
		assertFalse(path.isEmpty(), "the 30 and 33 points are 9 and 6 behind the freed car at 39");
		Location freedAt = fx.carAt.get(cars[0])[0];
		for (Location l : path) {
			assertTrue(gap(l, freedAt) >= FOLLOW_GAP - 1e-9, "path point x=" + l.getX() + " is within 6 of the freed car");
		}
		assertTrue(fx.log.state("parked").isEmpty(), "no parked bail");
	}

	@Test
	@DisplayName("follow_heldBehindFreedCar_stalledAfterFiveSeconds: the held car is released stalled after 5 s, the freed car is untouched")
	void follow_heldBehindFreedCar_stalledAfterFiveSeconds() {
		Entity[] cars = freedAheadOfDrivenCar();
		for (int i = 0; i < 7; i++) {
			fx.advance(1000);
			fx.creep(60);
			fx.tick();
		}

		assertEquals(1, fx.log.state("stalled").size(), "the held car was released stalled");
		verify(fx.cars).remove(cars[1]);
		verify(fx.cars, never()).remove(cars[0]);
		verify(fx.cars, times(1)).park(cars[0]);
		assertEquals(1, fx.log.state("freed").size());

		fx.advance(200_000);
		fx.sweep();
		verify(fx.cars, times(1)).remove(cars[0]);
		assertEquals(1, fx.log.state("expired").size(), "the freed car still expires at its own TTL");
	}

	// ------------------------------------------------------------------ m1: the tie-break on a looping trail

	@Test
	@DisplayName("follow_equalCursors_loopingTrail_rearCarTrimmed: the trail looped back so its head lies behind the tied pair: the car physically behind is still the one trimmed")
	void follow_equalCursors_loopingTrail_rearCarTrimmed() {
		fx.cop(11, CopState.PURSUING);
		Entity a = fx.convert();
		fx.carTo(a, 2);
		fx.tick();
		assertEquals(2, fx.carsMade.size());
		Entity b = fx.car();
		fx.carTo(a, 28);

		// the suspect loops: north along x=60, then back west along z=12 to x=21, so the head lies nearer the car at 27
		for (double z = 3; z <= 12; z += 3) {
			fx.advance(200);
			fx.targetPos[2] = z;
			fx.units.onCarMove(fx.target, new Location(fx.world, 60, 64, z));
		}
		for (double x = 57; x >= 21; x -= 3) {
			fx.advance(200);
			fx.targetPos[0] = x;
			fx.units.onCarMove(fx.target, new Location(fx.world, x, 64, 12));
		}

		fx.steers.clear();
		fx.tick();

		List<Location> pathB = lastSteerOf(b).path();
		Location aAt = fx.carAt.get(a)[0];
		for (Location l : pathB) {
			assertTrue(gap(l, aAt) >= FOLLOW_GAP - 1e-9, "B path point x=" + l.getX() + " is within 6 of the car ahead");
		}
		assertTrue(lastX(lastSteerOf(a).path()) >= 42.0 - 1e-9, "the car physically ahead is not trimmed");
	}
}

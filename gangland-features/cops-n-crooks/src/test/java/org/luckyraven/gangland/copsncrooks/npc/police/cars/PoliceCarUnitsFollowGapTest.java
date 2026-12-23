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

/**
 * 0.23.1 pre-gate T-1127 (acceptance round 4, B1): two police cars of one chase must not lock bumper to bumper. A car
 * steers along the trail but the path is cut FOLLOW_GAP (6.0) short of the nearest car of its own chase that is AHEAD
 * of it (a larger trail cursor), DRIVEN (not waiting) and in the same world; and no car is spawned within 6 blocks of
 * a live police car of the target. Scene (see {@link PoliceCarFixture}): spawn spot x=27, trail points every 3 blocks,
 * a car at x=27 may follow points up to x=45.
 */
@DisplayName("PoliceCarUnits follow gap (T-1127: no bumper-to-bumper pair)")
class PoliceCarUnitsFollowGapTest {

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

	/** Car A drove ahead to x=39 (its cursor is the later one); car B spawned behind it on x=27. Returns {A, B}. */
	private Entity[] pair() {
		fx.cop(11, CopState.PURSUING);
		Entity a = fx.convert();
		fx.carTo(a, 39);
		fx.tick();
		assertEquals(2, fx.carsMade.size(), "scene: the second car spawned 12 blocks behind the first");
		fx.steers.clear();
		return new Entity[] {a, fx.car()};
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

	@Test
	@DisplayName("follow_trimsPathShortOfCarAhead: the follower's steer path ends at least 6 blocks short of the DRIVEN car ahead, and is not empty")
	void follow_trimsPathShortOfCarAhead() {
		Entity[] cars = pair();
		fx.tick();
		List<Location> path = lastSteerOf(cars[1]).path();
		assertFalse(path.isEmpty(), "the 30 and 33 points are 9 and 6 behind the car at 39");
		Location ahead = fx.carAt.get(cars[0])[0];
		for (Location l : path) {
			assertTrue(gap(l, ahead) >= FOLLOW_GAP - 1e-9, "path point x=" + l.getX() + " is within 6 of the car ahead");
		}
		assertTrue(lastX(path) <= 33.0 + 1e-9);
		assertEquals(33.0, lastX(path), 1e-9, "the 33 point is the last one 6 blocks short of the car at 39");
	}

	@Test
	@DisplayName("follow_leaderUntrimmed: the car ahead steers its whole path, only the follower is cut")
	void follow_leaderUntrimmed() {
		Entity[] cars = pair();
		fx.tick();
		assertTrue(lastX(lastSteerOf(cars[0]).path()) >= 42.0 - 1e-9);
	}

	@Test
	@DisplayName("follow_waitingCarAheadTrims (0.23.2 T-1142, flips follow_waitingCarAheadDoesNotTrim): a WAITING car (he got out, it stands) is an obstacle: the follower's path is cut 6 short of it")
	void follow_waitingCarAheadTrims() {
		Entity[] cars = pair();
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.tick();
		assertEquals(1, fx.log.state("parked").size(), "scene: the car ahead is parked and waiting");
		fx.steers.clear();
		fx.tick();
		List<Location> path = lastSteerOf(cars[1]).path();
		assertFalse(path.isEmpty());
		assertEquals(33.0, lastX(path), 1e-9, "the 33 point is the last one 6 blocks short of the waiting car at 39");
	}

	@Test
	@DisplayName("follow_equalCursorsTrimFarther: two cars with the same trail cursor: the one farther from the trail head is trimmed behind the nearer one (T-1127 tie-break)")
	void follow_equalCursorsTrimFarther() {
		fx.cop(11, CopState.PURSUING);
		Entity a = fx.convert();
		fx.carTo(a, 2);
		fx.tick();
		assertEquals(2, fx.carsMade.size());
		Entity b = fx.car();
		fx.carTo(a, 28);
		fx.steers.clear();
		fx.tick();
		List<Location> pathB = lastSteerOf(b).path();
		assertTrue(pathB.isEmpty() || lastX(pathB) < 42.0 - 1e-9, "equal cursors: B, farther from the head, is trimmed behind A");
		assertTrue(lastX(lastSteerOf(a).path()) >= 42.0 - 1e-9, "equal cursors: A, nearer the head, is not trimmed");
	}

	@Test
	@DisplayName("follow_carInAnotherWorldDoesNotTrim: a car ahead in another world is skipped, nothing throws")
	void follow_carInAnotherWorldDoesNotTrim() {
		Entity[] cars = pair();
		fx.carAt.get(cars[0])[0] = new Location(mock(World.class), 39, 64, 0);
		assertDoesNotThrow(fx::tick);
		assertTrue(lastX(lastSteerOf(cars[1]).path()) >= 42.0 - 1e-9);
	}

	@Test
	@DisplayName("follow_carInNoWorldDoesNotTrim: a car ahead standing in no world is skipped, nothing throws")
	void follow_carInNoWorldDoesNotTrim() {
		Entity[] cars = pair();
		fx.carToNullWorld(cars[0]);
		assertDoesNotThrow(fx::tick);
		assertTrue(lastX(lastSteerOf(cars[1]).path()) >= 42.0 - 1e-9);
	}

	@Test
	@DisplayName("noSpawn_onLiveCar: the spawn spot (x=27) is where a live police car stands, so the second cop is not converted")
	void noSpawn_onLiveCar() {
		fx.cop(11, CopState.PURSUING);
		fx.convert();
		fx.tick();
		assertEquals(1, fx.carsMade.size());
		assertEquals(1, fx.spawnCalls.size());
	}

	@Test
	@DisplayName("noSpawn_withinSixOfLiveCar: a live car 4 blocks from the spawn spot blocks the conversion")
	void noSpawn_withinSixOfLiveCar() {
		fx.cop(11, CopState.PURSUING);
		Entity a = fx.convert();
		fx.carTo(a, 23);
		fx.tick();
		assertEquals(1, fx.spawnCalls.size());
	}

	@Test
	@DisplayName("noSpawn_onWaitingCar: a WAITING car standing on the spawn spot blocks the conversion too")
	void noSpawn_onWaitingCar() {
		fx.cop(11, CopState.PURSUING);
		fx.convert();
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.tick();
		assertEquals(1, fx.log.state("parked").size());
		assertEquals(1, fx.spawnCalls.size());
	}

	@Test
	@DisplayName("spawn_refusedSpotAheadOfLiveCar: a driven car 7 blocks behind the spawn spot (spot ahead of it, within SPAWN_CLEAR 24) blocks the conversion (T-1127)")
	void spawn_refusedSpotAheadOfLiveCar() {
		fx.cop(11, CopState.PURSUING);
		Entity a = fx.convert();
		fx.carTo(a, 20);
		fx.tick();
		assertEquals(1, fx.spawnCalls.size());
	}

	@Test
	@DisplayName("spawn_sevenBehindDrivenCar_allowed: a driven car 7 blocks ahead of the spawn spot (the spot is behind it) does not block the conversion; only the 6-block gap applies")
	void spawn_sevenBehindDrivenCar_allowed() {
		fx.cop(11, CopState.PURSUING);
		Entity a = fx.convert();
		fx.carTo(a, 34);
		fx.tick();
		assertEquals(2, fx.spawnCalls.size());
	}
}

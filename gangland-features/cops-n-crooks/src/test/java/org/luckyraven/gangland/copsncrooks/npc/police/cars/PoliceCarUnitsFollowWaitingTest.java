package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.config.PoliceCarSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 0.23.2 T-1142 (parity plan R1, P-N05-8): a police car that follows a WAITING police car of its own chase (its cop
 * got out at the trail end) must be cut short of it like a driven one, and at the trail end must park behind it with
 * its cop getting out, never idle against it until the 5 s stall release. Scene (see {@link PoliceCarFixture}): spawn
 * spot x=27, trail points every 3 blocks to x=60; the leader A (cop 10) is set down at x=47, the follower B (cop 11)
 * is spawned on x=27; B may follow points up to x=45 while he is still driving.
 */
@DisplayName("PoliceCarUnits follow a waiting car (T-1142: park behind it, cop gets out, no flap)")
class PoliceCarUnitsFollowWaitingTest {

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

	/**
	 * A converts at x=27, drives to x=47, its cop is set down (CUFFING): A is WAITING with a stale trail cursor; the
	 * same tick converts B (cop 11) on the spawn spot x=27. The suspect is still driving (the clock is untouched).
	 * Returns {A, B}; the recorded steers are cleared.
	 */
	private Entity[] stage() {
		fx.cop(11, CopState.PURSUING);
		Entity a = fx.convert();
		fx.carTo(a, 47);
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.tick();
		assertEquals(1, fx.log.state("parked").size(), "scene: the leader's cop got out");
		assertEquals(2, fx.carsMade.size(), "scene: the follower was converted in the same tick");
		fx.steers.clear();
		return new Entity[] {a, fx.car()};
	}

	private CopNpc follower() {
		return fx.cops.get(1);
	}

	private void copAt(CopNpc cop, double x) {
		fx.copLoc.get(cop)[0] = new Location(fx.world, x, 64, 0);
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

	/** The POLICE_CAR lines of this car, any state. */
	private List<String> linesOf(Entity car) {
		return fx.log.matching("POLICE_CAR .* car=" + car.getEntityId() + " .*");
	}

	private long stateLinesOf(Entity car, String state) {
		return linesOf(car).stream().filter(l -> l.contains(" state=" + state + " ")).count();
	}

	/** The follower at x=40 (7 behind the leader), the suspect stopped at the trail end: 1 s ticks, no creeping. */
	private void trailEndTicks(int seconds) {
		for (int i = 0; i < seconds; i++) {
			fx.advance(1000);
			fx.tick();
		}
	}

	/** A waiting at x=47, B moved to x=40 and parked behind it at the trail end (needs the T-1142 fix). */
	private Entity[] bothWaiting() {
		Entity[] cars = stage();
		fx.carTo(cars[1], 40);
		trailEndTicks(8);
		assertEquals(2, fx.log.state("parked").size(), "scene: the follower parked behind the waiting leader");
		return cars;
	}

	// ------------------------------------------------------------------ F1: a waiting car is an obstacle

	@Test
	@DisplayName("waitingLeader_cutsTheFollowersPath: leader waiting 20 blocks ahead of the follower: the follower's steer path ends at least 6 short of it, is not empty")
	void waitingLeader_cutsTheFollowersPath() {
		Entity[] cars = stage();
		fx.tick();
		List<Location> path = lastSteerOf(cars[1]).path();
		assertFalse(path.isEmpty(), "the 30 to 39 points are 17 to 8 behind the waiting car at 47");
		Location leader = fx.carAt.get(cars[0])[0];
		for (Location l : path) {
			assertTrue(gap(l, leader) >= FOLLOW_GAP - 1e-9, "path point x=" + l.getX() + " is within 6 of the waiting car");
		}
		assertEquals(39.0, lastX(path), 1e-9, "the 39 point is the last one 6 or more short of the car at 47");
	}

	@Test
	@DisplayName("waitingLeader_staleCursor_stillCutsPath: the follower's trail cursor is past the waiting leader's stale one: the path is cut all the same")
	void waitingLeader_staleCursor_stillCutsPath() {
		Entity[] cars = stage();
		fx.carTo(cars[1], 33);
		fx.tick();
		List<Location> path = lastSteerOf(cars[1]).path();
		assertFalse(path.isEmpty(), "the 36 and 39 points are 11 and 8 behind the waiting car at 47");
		for (Location l : path) {
			assertTrue(gap(l, fx.carAt.get(cars[0])[0]) >= FOLLOW_GAP - 1e-9, "path point x=" + l.getX() + " is within 6 of the waiting car");
		}
		assertEquals(39.0, lastX(path), 1e-9);
	}

	@Test
	@DisplayName("waitingLeaderInAnotherWorld_notAnObstacle: a waiting car in another world does not cut the path, nothing throws")
	void waitingLeaderInAnotherWorld_notAnObstacle() {
		Entity[] cars = stage();
		fx.carAt.get(cars[0])[0] = new Location(mock(World.class), 47, 64, 0);
		assertDoesNotThrow(fx::tick);
		assertTrue(lastX(lastSteerOf(cars[1]).path()) >= 45.0 - 1e-9);
	}

	@Test
	@DisplayName("waitingLeaderInNoWorld_notAnObstacle: a waiting car standing in no world does not cut the path, nothing throws")
	void waitingLeaderInNoWorld_notAnObstacle() {
		Entity[] cars = stage();
		fx.carToNullWorld(cars[0]);
		assertDoesNotThrow(fx::tick);
		assertTrue(lastX(lastSteerOf(cars[1]).path()) >= 45.0 - 1e-9);
	}

	@Test
	@DisplayName("followerAheadOfWaitingCar_pathUntouched: a waiting car 6 or more BEHIND the follower never trims the follower's path")
	void followerAheadOfWaitingCar_pathUntouched() {
		Entity[] cars = stage();
		fx.carTo(cars[0], 33);
		fx.carTo(cars[1], 45);
		fx.sightedAgo.set(0L);
		fx.tick();
		List<Location> path = lastSteerOf(cars[1]).path();
		assertFalse(path.isEmpty());
		assertTrue(lastX(path) >= 54.0 - 1e-9, "the points ahead of the follower are all kept");
	}

	// ------------------------------------------------------------------ F2: trail end, park instead of stall

	@Test
	@DisplayName("followerBehindWaitingLeader_parksAndCopGetsOut: trail end, follower 7 behind the waiting leader and not progressing: it parks (cop on foot, car waiting), is never stall-released or removed")
	void followerBehindWaitingLeader_parksAndCopGetsOut() {
		Entity[] cars = stage();
		fx.carTo(cars[1], 40);
		trailEndTicks(8);
		assertEquals(0, fx.log.state("stalled").size(), "no stall release behind a waiting car");
		verify(fx.cars, never()).remove(cars[1]);
		verify(fx.cars, times(1)).park(cars[1]);
		verify(follower(), times(1)).setMounted(false);
		assertEquals(1, stateLinesOf(cars[1], "parked"), "the follower got out once");
		assertEquals(CopState.PURSUING, follower().getCurrentState(), "its cop is on foot and still pursuing");
		verify(fx.cars, never()).remove(cars[0]);
	}

	@Test
	@DisplayName("followerParked_oneLinePerStateChange: after the follower parked, 10 more ticks write no further POLICE_CAR line for it (spawned and parked only)")
	void followerParked_oneLinePerStateChange() {
		Entity[] cars = bothWaiting();
		int before = linesOf(cars[1]).size();
		trailEndTicks(10);
		assertEquals(before, linesOf(cars[1]).size(), "no per-tick line");
		assertEquals(2, before, "spawned and parked");
		assertEquals(1, stateLinesOf(cars[1], "spawned"));
	}

	@Test
	@DisplayName("drivingSuspect_followerHeldByWaitingLeader_noGetOut: the suspect keeps driving: the held follower brakes (no forward steer) and never gets out; the shipped stall release applies after 5 s")
	void drivingSuspect_followerHeldByWaitingLeader_noGetOut() {
		Entity[] cars = stage();
		fx.carTo(cars[1], 40);
		for (int i = 0; i < 7; i++) {
			fx.advance(1000);
			fx.creep(60);
			fx.tick();
			if (i < 4) {
				PoliceCarFixture.Steer s = lastSteerOf(cars[1]);
				assertFalse(s.forward(), "held behind the waiting car: brake and wait");
				assertTrue(s.path().isEmpty());
			}
		}
		assertEquals(0, stateLinesOf(cars[1], "parked"), "no getOut while the suspect drives");
		assertEquals(1, fx.log.state("stalled").size(), "the shipped stall release stays");
		verify(fx.cars).remove(cars[1]);
	}

	@Test
	@DisplayName("followerHaltedFarBehindWaitingLeader_parks: a steered follower halts 10.5 behind the waiting leader (x=36.5, trail cut at 39): it parks within the 14 reach, never stall-released (judge r1 F2)")
	void followerHaltedFarBehindWaitingLeader_parks() {
		Entity[] cars = stage();
		fx.carTo(cars[1], 36.5);
		trailEndTicks(8);
		assertEquals(0, fx.log.state("stalled").size(), "no stall release behind a waiting car");
		verify(fx.cars, never()).remove(cars[1]);
		assertEquals(1, stateLinesOf(cars[1], "parked"), "the follower got out once");
	}

	@Test
	@DisplayName("freedCutAfterWaitingCut_stillStalls: a waiting car cuts the follower's path but a nearer freed car cuts it shorter: the follower is stall-released, never parked (D-21, judge r1)")
	void freedCutAfterWaitingCut_stillStalls() {
		PoliceCarSettings d = PoliceCarSettings.DEFAULT;
		fx.settings.set(new PoliceCarSettings(d.enabled(), d.minLevel(), d.carType(), 3, d.bailDistance(), d.remountRadius(),
		                                      d.freeCarSeconds()));
		fx.cop(11, CopState.PURSUING);
		fx.cop(12, CopState.PURSUING);
		Entity a = fx.convert();
		fx.carTo(a, 46);
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.tick();
		assertEquals(1, fx.log.state("parked").size(), "scene: the leader's cop got out");
		Entity b = fx.car();
		fx.carTo(b, 42);
		fx.tick();
		assertEquals(3, fx.carsMade.size(), "scene: the third car was converted");
		Entity c = fx.car();
		fx.units.onDriverDeath(follower());
		fx.carTo(c, 33);
		fx.steers.clear();
		trailEndTicks(8);
		assertEquals(0, stateLinesOf(c, "parked"), "a freed car is no waiting leader: no getOut");
		assertEquals(1, fx.log.state("stalled").size(), "released stalled as shipped");
		verify(fx.cars).remove(c);
	}

	// ------------------------------------------------------------------ F4: remount

	@Test
	@DisplayName("suspectDrivesOff_bothRemount: both cars wait; the suspect drives off: each cop walks to and re-seats in his OWN car (shipped remount rule)")
	void suspectDrivesOff_bothRemount() {
		Entity[] cars = bothWaiting();
		clearInvocations(fx.rider(), follower(), fx.cars);
		fx.setState(fx.rider(), CopState.PURSUING);
		copAt(fx.rider(), 46);
		copAt(follower(), 39);
		fx.driveTo(100, 200);
		fx.tick();
		assertEquals(2, fx.log.state("remounted").size());
		verify(fx.cars).seat(cars[0], fx.body(fx.rider()));
		verify(fx.cars).seat(cars[1], fx.body(follower()));
		verify(fx.rider()).setMounted(true);
		verify(follower()).setMounted(true);
		assertEquals(1, stateLinesOf(cars[1], "remounted"));
	}

	@Test
	@DisplayName("followerRemountsFirst_noGetOutRemountFlap: the follower re-seats while the leader still waits ahead: 40 ticks later it was parked once, remounted once, never parked again; its path stays cut short of the leader")
	void followerRemountsFirst_noGetOutRemountFlap() {
		Entity[] cars = bothWaiting();
		clearInvocations(fx.rider(), follower(), fx.cars);
		fx.setState(fx.rider(), CopState.PURSUING);
		copAt(fx.rider(), 27);
		copAt(follower(), 39);
		fx.driveTo(100, 200);
		fx.steers.clear();
		for (int i = 0; i < 40; i++) {
			fx.advance(150);
			fx.creep(100);
			fx.tick();
		}
		assertEquals(1, stateLinesOf(cars[1], "remounted"), "re-seated once");
		assertEquals(1, stateLinesOf(cars[1], "parked"), "never parked a second time while the suspect drives");
		verify(follower(), times(1)).setMounted(true);
		Location leader = fx.carAt.get(cars[0])[0];
		boolean steered = false;
		for (PoliceCarFixture.Steer s : fx.steers) {
			if (s.car() == cars[1]) {
				steered = true;
				for (Location l : s.path()) {
					assertTrue(gap(l, leader) >= FOLLOW_GAP - 1e-9, "driven follower path point x=" + l.getX() + " is within 6 of the waiting leader");
				}
			}
		}
		assertTrue(steered, "the re-seated follower was steered");
	}

	@Test
	@DisplayName("endAll_removesBothWaitingCars: a reload with the follower parked behind the leader removes both cars once")
	void endAll_removesBothWaitingCars() {
		Entity[] cars = bothWaiting();
		fx.units.endAll();
		verify(fx.cars, times(1)).remove(cars[0]);
		verify(fx.cars, times(1)).remove(cars[1]);
		assertEquals(0, fx.log.state("stalled").size());
	}

	// ------------------------------------------------------------------ D-21: a freed car keeps the stall rule

	@Test
	@DisplayName("freedCarAhead_keepsShippedStallRule: a FREED car 7 ahead at the trail end: the follower is released stalled after 5 s as shipped, never parked behind it (D-21)")
	void freedCarAhead_keepsShippedStallRule() {
		fx.cop(11, CopState.PURSUING);
		Entity a = fx.convert();
		fx.carTo(a, 47);
		fx.tick();
		assertEquals(2, fx.carsMade.size(), "scene: the second car spawned");
		Entity b = fx.car();
		fx.units.onDriverDeath(fx.rider());
		fx.carTo(b, 40);
		fx.steers.clear();
		trailEndTicks(8);
		assertEquals(1, fx.log.state("stalled").size(), "released stalled as shipped");
		verify(fx.cars).remove(b);
		verify(fx.cars, never()).remove(a);
		assertEquals(0, stateLinesOf(b, "parked"), "a freed car is no waiting leader: no getOut");
	}
}

package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.config.PoliceCarSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.mockito.InOrder;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 0.23.1 lane C3a (police-cars-drive): {@link PoliceCarUnits} converts a pursuing cop into a police car driver, drives
 * the suspect's trail, gets him out (the car stays), sends him home on foot, stalls, loses the car and cleans up
 * (P-CAR-1, -2, -3, -4b, -5, -8, -9, -13). Every unit is built through the PUBLIC constructor (see
 * {@link PoliceCarFixture}); {@code NpcCars} is mocked, so none of this needs gadget code. The scene numbers (trail
 * every 3 blocks at 200 ms, car spawned on x=27, followable up to x=45) are in the fixture's class comment.
 */
@DisplayName("PoliceCarUnits (C3a: convert, drive, get out, home, stall, car gone, clean-up)")
class PoliceCarUnitsTest {

	private static final String NO_GADGET = "Police cars: the gadget module is not installed, cops chase drivers on foot";

	private PoliceCarFixture fx;

	@BeforeEach
	void setUp() {
		fx = new PoliceCarFixture();
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	private static PoliceCarSettings withType(String carType) {
		PoliceCarSettings d = PoliceCarSettings.DEFAULT;
		return new PoliceCarSettings(d.enabled(), d.minLevel(), carType, d.maxPerChase(), d.bailDistance(),
		                             d.remountRadius(), d.freeCarSeconds());
	}

	private static PoliceCarSettings withCap(int maxPerChase) {
		PoliceCarSettings d = PoliceCarSettings.DEFAULT;
		return new PoliceCarSettings(d.enabled(), d.minLevel(), d.carType(), maxPerChase, d.bailDistance(),
		                             d.remountRadius(), d.freeCarSeconds());
	}

	private static PoliceCarSettings disabled() {
		PoliceCarSettings d = PoliceCarSettings.DEFAULT;
		return new PoliceCarSettings(false, d.minLevel(), d.carType(), d.maxPerChase(), d.bailDistance(),
		                             d.remountRadius(), d.freeCarSeconds());
	}

	private static List<Double> xs(List<Location> path) {
		List<Double> out = new ArrayList<>();
		for (Location l : path) {
			out.add(l.getX());
		}
		return out;
	}

	private void verifyNoSpawn() {
		verify(fx.cars, never()).spawn(anyString(), any(Location.class), any(UUID.class));
	}

	/** No steer since the conversion tick. */
	private void verifyNoSteer() {
		assertTrue(fx.steers.isEmpty(), fx.steers.toString());
	}

	// -- convert (R2, P-CAR-1) -------------------------------------------------------

	@Test
	@DisplayName("convert_happyPath_order: spawn(sports_car, at, POLICE), body.teleport, seat, then setMounted(true) and one 'spawned' debug line")
	void convert_happyPath_order() {
		fx.chase();
		fx.tick();
		Entity       car   = fx.car();
		CopNpc       rider = fx.rider();
		LivingEntity body  = fx.body(rider);

		InOrder order = inOrder(fx.cars, body, rider);
		order.verify(fx.cars).spawn(eq("sports_car"), any(Location.class), eq(PoliceCarUnits.POLICE));
		order.verify(body).teleport(any(Location.class));
		order.verify(fx.cars).seat(car, body);
		order.verify(rider).setMounted(true);
		assertEquals(1, fx.spawnCalls.size());
		assertEquals(27.0, fx.spawnCalls.get(0).at().getX(), 1e-9, "the spawn point is the trail point 32 blocks behind");
		assertEquals(List.of("POLICE_CAR Runner cop=" + fx.npcId(rider) + " car=" + car.getEntityId() + " body="
		                     + body.getEntityId() + " state=spawned at=27,64,0"), fx.log.matching("POLICE_CAR .*"));
	}

	@Test
	@DisplayName("convert_facesAlongTrail: the spawn yaw points from the spawn trail point to the next trail point (+x = 270 degrees)")
	void convert_facesAlongTrail() {
		fx.chase();
		fx.tick();
		float yaw = fx.spawnCalls.get(0).at().getYaw();
		assertEquals(270.0, ((yaw % 360) + 360) % 360, 0.5);
	}

	@Test
	@DisplayName("convert_drivesInTheSameTick: the new car is steered along the trail in the conversion tick, not one AI tick later")
	void convert_drivesInTheSameTick() {
		fx.chase();
		fx.tick();
		assertEquals(1, fx.steers.size());
		assertEquals(fx.car(), fx.lastSteer().car());
		assertTrue(fx.lastSteer().forward());
		assertEquals(List.of(30.0, 33.0, 36.0, 39.0, 42.0, 45.0), xs(fx.lastSteer().path()));
	}

	@Test
	@DisplayName("convert_firstTickDrives: the tick after the conversion steers forward along a non-empty trail path, no parked line, one debug line in all")
	void convert_firstTickDrives() {
		Entity car = fx.convert();
		verifyNoSteer();
		fx.advance(50);
		fx.tick();
		fx.advance(50);
		fx.tick();
		assertEquals(2, fx.steers.size());
		for (PoliceCarFixture.Steer s : fx.steers) {
			assertEquals(car, s.car());
			assertTrue(s.forward());
			assertFalse(s.path().isEmpty());
		}
		assertEquals(30.0, fx.steers.get(0).path().get(0).getX(), 1e-9);
		assertTrue(fx.log.state("parked").isEmpty());
		assertEquals(1, fx.log.matching("POLICE_CAR .*").size(), "once per transition, never per tick (D-231-04)");
	}

	@Test
	@DisplayName("noConvert_belowLevel: wanted level 1 under Min_Level 2 spawns nothing")
	void noConvert_belowLevel() {
		fx.chase();
		fx.level.set(1);
		fx.tick();
		verifyNoSpawn();
	}

	@Test
	@DisplayName("noConvert_disabled: Cops.Police_Cars.Enabled false spawns nothing")
	void noConvert_disabled() {
		fx.chase();
		fx.settings.set(disabled());
		fx.tick();
		verifyNoSpawn();
	}

	@Test
	@DisplayName("noConvert_notDriving: the last CarMoveEvent was 2001 ms ago, so he is on foot and no car is spawned")
	void noConvert_notDriving() {
		fx.chase();
		fx.advance(2001);
		fx.tick();
		verifyNoSpawn();
	}

	@Test
	@DisplayName("convert_drivingBoundary: exactly 2000 ms after the last CarMoveEvent he still counts as driving")
	void convert_drivingBoundary() {
		fx.chase();
		fx.advance(2000);
		fx.tick();
		verify(fx.cars).spawn(anyString(), any(Location.class), any(UUID.class));
	}

	@Test
	@DisplayName("noConvert_unseen: the squad has no fresh sighting, so no car is spawned")
	void noConvert_unseen() {
		fx.chase();
		fx.fresh.set(false);
		fx.tick();
		verifyNoSpawn();
	}

	@Test
	@DisplayName("noConvert_pointNewerThanSighting: the point 32 back is newer than the last sighting (no later point at or before it), so no car")
	void noConvert_pointNewerThanSighting() {
		fx.chase();
		fx.sightedAgo.set(3000L);
		fx.tick();
		verifyNoSpawn();
	}

	@Test
	@DisplayName("noConvert_neverSighted: millisSinceSighting = Long.MAX_VALUE means nothing is newer than it, so no car")
	void noConvert_neverSighted() {
		fx.chase();
		fx.sightedAgo.set(Long.MAX_VALUE);
		assertDoesNotThrow(fx::tick);
		verifyNoSpawn();
	}

	@Test
	@DisplayName("noConvert_noGadget_oneInfo: no NpcCars for two ticks (target not driving, level 0) gives no spawn and exactly one INFO with the shipped text")
	void noConvert_noGadget_oneInfo() {
		fx.carsPresent.set(false);
		fx.level.set(0);
		fx.tick();
		fx.tick();
		verifyNoSpawn();
		assertEquals(List.of(NO_GADGET), fx.log.infos);
	}

	@Test
	@DisplayName("noConvert_noGadget_disabledNoInfo: with Enabled false the missing gadget is not announced")
	void noConvert_noGadget_disabledNoInfo() {
		fx.carsPresent.set(false);
		fx.settings.set(disabled());
		fx.tick();
		assertTrue(fx.log.infos.isEmpty());
	}

	@Test
	@DisplayName("cars_lookedUpPerUse: the gadget appearing after a tick without it is picked up (the NpcCars supplier is never cached)")
	void cars_lookedUpPerUse() {
		fx.chase();
		fx.carsPresent.set(false);
		fx.tick();
		verifyNoSpawn();
		fx.carsPresent.set(true);
		fx.tick();
		verify(fx.cars).spawn(anyString(), any(Location.class), any(UUID.class));
		assertTrue(fx.carsLookups.get() >= 2);
		assertEquals(1, fx.log.infos.size());
	}

	@Test
	@DisplayName("convert_unknownType_fallsBack: an unknown Car_Type sends a sports_car, with one warning per id")
	void convert_unknownType_fallsBack() {
		fx.chase();
		fx.cop(11, CopState.PURSUING);
		fx.settings.set(withType("police_cruiser"));
		fx.unknownTypes.add("police_cruiser");
		fx.seatWorks.set(false); // no car stays, so the first one does not block the second cop's
		fx.tick();
		fx.tick();
		assertEquals(List.of("police_cruiser", "sports_car", "police_cruiser", "sports_car"),
		             fx.spawnCalls.stream().map(PoliceCarFixture.Spawn::carId).toList());
		assertEquals(2, fx.carsMade.size());
		assertEquals(List.of("Police cars: unknown Car_Type 'police_cruiser', sending sports_car instead"),
		             fx.log.warnings);
	}

	@Test
	@DisplayName("noConvert_unknownSportsCar: Car_Type sports_car itself unknown is asked for once and warns that no police cars come")
	void noConvert_unknownSportsCar() {
		fx.chase();
		fx.unknownTypes.add("sports_car");
		fx.tick();
		assertEquals(1, fx.spawnCalls.size());
		assertTrue(fx.carsMade.isEmpty());
		assertEquals(List.of("Police cars: unknown Car_Type 'sports_car', no police cars"), fx.log.warnings);
	}

	@Test
	@DisplayName("noConvert_unknownType_warnOncePerId: Car_Type and sports_car both unknown: no car, one warning per id; a second unknown id warns again")
	void noConvert_unknownType_warnOncePerId() {
		fx.chase();
		fx.unknownTypes.add("sports_car");
		fx.cop(11, CopState.PURSUING);
		fx.cop(12, CopState.PURSUING);
		fx.settings.set(withType("nope"));
		fx.unknownTypes.add("nope");
		fx.tick();
		fx.tick();
		fx.tick();
		assertEquals(List.of("Police cars: unknown Car_Type 'nope', no police cars"), fx.log.warnings);
		assertTrue(fx.carsMade.isEmpty());

		fx.cop(13, CopState.PURSUING);
		fx.settings.set(withType("nope2"));
		fx.unknownTypes.add("nope2");
		fx.tick();
		assertEquals(List.of("Police cars: unknown Car_Type 'nope', no police cars",
		                     "Police cars: unknown Car_Type 'nope2', no police cars"), fx.log.warnings);
	}

	@Test
	@DisplayName("noConvert_watchedCop: a cop standing where a player has him in view is not converted")
	void noConvert_watchedCop() {
		fx.chase();
		fx.watchedX.add(10.0);
		fx.tick();
		verifyNoSpawn();
	}

	@Test
	@DisplayName("noConvert_watchedTrail: every trail point 32+ blocks behind is watched, so no usable spawn point")
	void noConvert_watchedTrail() {
		fx.chase();
		for (int x = 3; x <= 27; x += 3) {
			fx.watchedX.add((double) x);
		}
		fx.tick();
		verifyNoSpawn();
	}

	@Test
	@DisplayName("noConvert_capReached: a DRIVEN and a WAITING unit fill Max_Per_Chase 2, a third cop is not converted")
	void noConvert_capReached() {
		fx.chase();
		fx.cop(11, CopState.PURSUING);
		fx.tick();
		assertEquals(1, fx.carsMade.size());
		fx.carTo(fx.car(), 2);
		fx.tick();
		assertEquals(2, fx.carsMade.size());
		fx.cop(12, CopState.PURSUING);
		fx.carTo(fx.car(), -30);
		fx.tick();
		verify(fx.cars, times(2)).spawn(anyString(), any(Location.class), any(UUID.class));

		fx.setState(fx.rider(), CopState.CUFFING);
		fx.tick();
		verify(fx.cars).park(fx.carsMade.get(0));
		verify(fx.cars, times(2)).spawn(anyString(), any(Location.class), any(UUID.class));
	}

	@Test
	@DisplayName("noConvert_capZero: Max_Per_Chase 0 never converts")
	void noConvert_capZero() {
		fx.chase();
		fx.settings.set(withCap(0));
		fx.tick();
		fx.tick();
		verifyNoSpawn();
	}

	@Test
	@DisplayName("noConvert_alreadySeated: a cop who isMounted (the mounted unit's rider) is not converted")
	void noConvert_alreadySeated() {
		fx.chase();
		fx.rider().setMounted(true);
		fx.tick();
		verifyNoSpawn();
	}

	@Test
	@DisplayName("noConvert_handler: a cop the handlerOf predicate claims is not converted (T-1055, public constructor)")
	void noConvert_handler() {
		fx.chase();
		fx.handlers.add(fx.rider());
		fx.tick();
		verifyNoSpawn();
	}

	@Test
	@DisplayName("noConvert_waitingHorse: a cop whose horse waits (horseOf true, isMounted false) is not converted (public constructor)")
	void noConvert_waitingHorse() {
		fx.chase();
		fx.horses.add(fx.rider());
		fx.tick();
		verifyNoSpawn();
	}

	@Test
	@DisplayName("noConvert_triedOnce: a cop whose attempt failed is never tried again, even when the next attempt would work")
	void noConvert_triedOnce() {
		fx.chase();
		fx.unknownTypes.add("sports_car");
		fx.tick();
		fx.unknownTypes.clear();
		fx.tick();
		fx.tick();
		verify(fx.cars, times(1)).spawn(anyString(), any(Location.class), any(UUID.class));
	}

	@ParameterizedTest
	@EnumSource(value = CopState.class, mode = EnumSource.Mode.EXCLUDE, names = {"PURSUING", "COMBAT"})
	@DisplayName("noConvert_stateAllowList: only PURSUING and COMBAT cops are converted (TRANSPORTING, POSTED, GUARDING, RETURNING ... never)")
	void noConvert_stateAllowList(CopState state) {
		fx.chase();
		fx.setState(fx.rider(), state);
		fx.tick();
		verifyNoSpawn();
	}

	@ParameterizedTest
	@EnumSource(value = CopState.class, names = {"PURSUING", "COMBAT"})
	@DisplayName("convert_stateAllowList: PURSUING and COMBAT cops are converted")
	void convert_stateAllowList(CopState state) {
		fx.chase();
		fx.setState(fx.rider(), state);
		fx.tick();
		verify(fx.cars).spawn(anyString(), any(Location.class), any(UUID.class));
	}

	@Test
	@DisplayName("noConvert_noTrailPoint32Back: a trail only 21 blocks long has no point 32 behind the target")
	void noConvert_noTrailPoint32Back() {
		fx.driveTo(21, 200);
		fx.tick();
		verifyNoSpawn();
	}

	@Test
	@DisplayName("noConvert_nullWorld: a cop body standing in no world is neither converted nor an exception")
	void noConvert_nullWorld() {
		fx.chase();
		fx.copLoc.get(fx.rider())[0] = new Location(null, 10, 64, 0);
		assertDoesNotThrow(fx::tick);
		verifyNoSpawn();
	}

	@Test
	@DisplayName("seatFalse_removesCarCopOnFoot: seat false removes the new car, the cop is never flagged mounted and is tried for good")
	void seatFalse_removesCarCopOnFoot() {
		fx.chase();
		fx.seatWorks.set(false);
		fx.tick();
		Entity car = fx.car();
		verify(fx.cars).remove(car);
		verify(fx.rider(), never()).setMounted(true);
		assertTrue(fx.log.state("spawned").isEmpty());
		fx.tick();
		verify(fx.cars, times(1)).spawn(anyString(), any(Location.class), any(UUID.class));
	}

	// -- drive (R4, R6, P-CAR-2) -----------------------------------------------------

	@Test
	@DisplayName("drive_pathIsTrailNotTarget: the steer path is trail points bounded by the last sighting and 16 points, never the target's own spot")
	void drive_pathIsTrailNotTarget() {
		fx.convert();
		fx.advance(50);
		fx.tick();
		List<Location> path = fx.lastSteer().path();
		assertFalse(path.isEmpty());
		assertTrue(path.size() <= 16);
		assertEquals(List.of(30.0, 33.0, 36.0, 39.0, 42.0, 45.0), xs(path),
		             "points after the spawn point and not newer than the sighting (x=45, 1 s ago)");
		assertTrue(fx.steers.stream().noneMatch(s -> s.path().equals(List.of(new Location(fx.world, 60, 64, 0)))));
	}

	@Test
	@DisplayName("drive_skippedPointsNeverBackwards: a car that jumped past 4 points drives on from the nearest point, no passed point in the path")
	void drive_skippedPointsNeverBackwards() {
		Entity car = fx.convert();
		fx.carTo(car, 39.0);
		fx.tick();
		assertTrue(fx.lastSteer().forward());
		assertEquals(List.of(42.0, 45.0), xs(fx.lastSteer().path()));
	}

	@Test
	@DisplayName("drive_emptyPathDrivingSeen_waitsInCar: no point left, target driving, unseen 2 s: steer(car, false, []) and he stays seated, no parked line")
	void drive_emptyPathDrivingSeen_waitsInCar() {
		Entity car = fx.convert();
		fx.carTo(car, 30.0);
		fx.sightedAgo.set(2000L);
		fx.tick();
		verify(fx.cars).steer(car, false, List.of());
		verify(fx.cars, never()).park(any(Entity.class));
		verify(fx.rider(), never()).setMounted(false);
		assertTrue(fx.log.state("parked").isEmpty());
	}

	@Test
	@DisplayName("drive_arriveDropSharedWithStall (design 14 #8): car 2.2 from the head, target creeping for 6 s: path empty, brake and wait, no stalled line")
	void drive_arriveDropSharedWithStall() {
		Entity car = fx.convert();
		fx.carTo(car, 57.8);
		fx.sightedAgo.set(0L);
		for (int i = 0; i < 6; i++) {
			fx.advance(1000);
			fx.creep(61);
			fx.tick();
		}
		assertEquals(6, fx.steers.size());
		for (PoliceCarFixture.Steer s : fx.steers) {
			assertFalse(s.forward());
			assertTrue(s.path().isEmpty());
		}
		verify(fx.cars, never()).remove(any(Entity.class));
		verify(fx.cars, never()).park(any(Entity.class));
		assertTrue(fx.log.state("stalled").isEmpty());
	}

	@Test
	@DisplayName("drive_stoppedTrim (design 14 #10): newest move 600 ms old drops the points within 6.0 of the trail head from the path; 3 before the head is gone, 9 before is kept")
	void drive_stoppedTrim() {
		fx.convert();
		fx.sightedAgo.set(0L);
		fx.advance(600);
		fx.tick();
		PoliceCarFixture.Steer s = fx.lastSteer();
		assertTrue(s.forward());
		List<Double> x = xs(s.path());
		assertTrue(x.contains(51.0), "9 before the head is kept");
		assertFalse(x.contains(57.0), "3 before the head is trimmed");
		assertFalse(x.contains(60.0), "the head is trimmed");
	}

	@Test
	@DisplayName("drive_notTrimmedWhileMoving: newest move 400 ms old keeps the head point in the path")
	void drive_notTrimmedWhileMoving() {
		fx.convert();
		fx.sightedAgo.set(0L);
		fx.advance(400);
		fx.tick();
		assertTrue(xs(fx.lastSteer().path()).contains(60.0));
	}

	@Test
	@DisplayName("drive_stoppedTrim_emptyThenOut: stopped target, car by the last kept point: brake and wait, no stall; 2001 ms after his last move the empty path parks him")
	void drive_stoppedTrim_emptyThenOut() {
		Entity car = fx.convert();
		fx.sightedAgo.set(0L);
		fx.carTo(car, 52.0);
		fx.advance(600);
		fx.tick();
		verify(fx.cars).steer(car, false, List.of());
		verify(fx.cars, never()).park(any(Entity.class));
		assertTrue(fx.log.state("stalled").isEmpty());

		fx.advance(1401);
		fx.tick();
		verify(fx.cars).park(car);
		verify(fx.rider()).setMounted(false);
		assertEquals(1, fx.log.state("parked").size());
	}

	@Test
	@DisplayName("drive_pauseNavigationAfterSteer: every AI tick steers the car, then pauses the rider's own navigation (F17 order)")
	void drive_pauseNavigationAfterSteer() {
		fx.convert();
		fx.advance(50);
		fx.tick();
		fx.advance(50);
		fx.tick();
		assertEquals(List.of("steer", "pause", "steer", "pause"), fx.events);
	}

	@Test
	@DisplayName("arrive_isThree: a point 3.0 away is kept, a point 2.5 away is dropped (CarTrail.ARRIVE = the steer javadoc's 3 blocks)")
	void arrive_isThree() {
		Entity car = fx.convert();
		assertEquals(3.0, CarTrail.ARRIVE);
		fx.carTo(car, 27.5);
		fx.tick();
		assertEquals(33.0, fx.lastSteer().path().get(0).getX(), 1e-9);
	}

	@Test
	@DisplayName("drive_nullWorld_noSteer: a car standing in no world is not steered and nothing throws")
	void drive_nullWorld_noSteer() {
		Entity car = fx.convert();
		fx.carToNullWorld(car);
		assertDoesNotThrow(fx::tick);
		verifyNoSteer();
	}

	// -- get out (R7, P-CAR-3) -------------------------------------------------------

	@ParameterizedTest
	@EnumSource(value = CopState.class, names = {"CUFFING", "GUARDING", "WARNING", "TRANSPORTING", "POSTED", "PATROL", "OVERWATCH"})
	@DisplayName("getOut_a_nonChaseState: any state that is not a chase or a way home parks the car and sets him down on foot, no steer that tick")
	void getOut_a_nonChaseState(CopState state) {
		Entity car = fx.convert();
		fx.advance(50);
		fx.tick();
		int before = fx.steers.size();
		fx.setState(fx.rider(), state);
		fx.tick();
		verify(fx.cars).park(car);
		verify(fx.rider()).setMounted(false);
		assertEquals(1, fx.log.state("parked").size());
		assertEquals(before, fx.steers.size());
		fx.tick();
		verify(fx.cars, times(1)).park(car);
		verify(fx.rider(), times(1)).setMounted(false);
		assertEquals(before, fx.steers.size());
	}

	@Test
	@DisplayName("getOut_b_withinBail: target not driving and the car 8 blocks away (Bail_Distance 10): parked")
	void getOut_b_withinBail() {
		Entity car = fx.convert();
		fx.carTo(car, 52.0);
		fx.advance(2001);
		fx.tick();
		verify(fx.cars).park(car);
		verify(fx.rider()).setMounted(false);
		assertEquals(1, fx.log.state("parked").size());
	}

	@Test
	@DisplayName("getOut_b_farWithPath_keepsDriving: target on foot but the car 16 blocks short with trail left: still pedalling, not parked")
	void getOut_b_farWithPath_keepsDriving() {
		Entity car = fx.convert();
		fx.carTo(car, 44.0);
		fx.advance(2001);
		fx.tick();
		assertTrue(fx.lastSteer().forward());
		assertFalse(fx.lastSteer().path().isEmpty());
		verify(fx.cars, never()).park(any(Entity.class));
	}

	@Test
	@DisplayName("getOut_b_onFootSeenFarEmptyPath: target on foot 40 blocks off, path empty: parked on that tick, never steered toward him")
	void getOut_b_onFootSeenFarEmptyPath() {
		Entity car = fx.convert();
		fx.carTo(car, 60.0);
		fx.targetPos[0] = 100;
		fx.advance(2001);
		fx.tick();
		verify(fx.cars).park(car);
		assertEquals(1, fx.log.state("parked").size());
		verifyNoSteer();
	}

	@Test
	@DisplayName("getOut_c_unseen5s: path empty, target driving, unseen 5000 ms: parked")
	void getOut_c_unseen5s() {
		Entity car = fx.convert();
		fx.sightedAgo.set(5000L);
		fx.tick();
		verify(fx.cars).park(car);
		verify(fx.rider()).setMounted(false);
		assertEquals(1, fx.log.state("parked").size());
	}

	@Test
	@DisplayName("getOut_c_boundary: unseen 4999 ms only waits in the car, 5000 ms parks")
	void getOut_c_boundary() {
		Entity car = fx.convert();
		fx.sightedAgo.set(4999L);
		fx.tick();
		verify(fx.cars).steer(car, false, List.of());
		verify(fx.cars, never()).park(any(Entity.class));
		fx.sightedAgo.set(5000L);
		fx.tick();
		verify(fx.cars).park(car);
	}

	@Test
	@DisplayName("ownSight_extendsTrail: the squad last saw him 4 s ago, but the cop in the car sees him: the car may follow the trail up to now")
	void ownSight_extendsTrail() {
		Entity car = fx.convert();
		fx.carTo(car, 45.0);
		fx.fresh.set(false);
		fx.ownSight.set(true);
		fx.sightedAgo.set(4000L);
		fx.tick();
		assertEquals(List.of(48.0, 51.0, 54.0, 57.0, 60.0), xs(fx.lastSteer().path()));
	}

	@Test
	@DisplayName("ownSight_holdsTheUnseenClock: path empty and the squad blind for 5 s: he stays in the car while he sees the suspect himself, and gets out 5 s after his own last look")
	void ownSight_holdsTheUnseenClock() {
		Entity car = fx.convert();
		fx.carTo(car, 60.0);
		fx.fresh.set(false);
		fx.sightedAgo.set(Long.MAX_VALUE);
		fx.ownSight.set(true);
		fx.creep(60.5);
		fx.tick();
		verify(fx.cars, never()).park(any(Entity.class));

		fx.ownSight.set(false);
		fx.advance(4999);
		fx.creep(60.5);
		fx.tick();
		verify(fx.cars, never()).park(any(Entity.class));
		fx.advance(1);
		fx.creep(60.5);
		fx.tick();
		verify(fx.cars).park(car);
	}

	@Test
	@DisplayName("ownSight_oneLinePerChange: 'own_sight' is logged when his own sight takes over from the squad's, not on every tick, and again after the squad had him in between")
	void ownSight_oneLinePerChange() {
		Entity car = fx.convert();
		fx.ownSight.set(true);
		fx.tick();
		assertTrue(fx.log.state("own_sight").isEmpty(), "the squad sees him itself");
		fx.fresh.set(false);
		fx.tick();
		fx.tick();
		assertEquals(List.of("POLICE_CAR Runner cop=" + fx.npcId(fx.rider()) + " car=" + car.getEntityId() + " body="
		                     + fx.body(fx.rider()).getEntityId() + " state=own_sight at=27,64,0"),
		             fx.log.state("own_sight"));
		fx.fresh.set(true);
		fx.tick();
		fx.fresh.set(false);
		fx.tick();
		assertEquals(2, fx.log.state("own_sight").size());
	}

	@Test
	@DisplayName("getOut_unaskedExit: body.getVehicle() is no longer the car: WAITING, setMounted(false) once, one parked line, no steer; no second write")
	void getOut_unaskedExit() {
		fx.convert();
		fx.setVehicle(fx.rider(), null);
		fx.tick();
		verify(fx.rider()).setMounted(false);
		assertEquals(1, fx.log.state("parked").size());
		verifyNoSteer();
		clearInvocations(fx.rider());
		fx.fresh.set(false); // C3b scene: with a fresh sighting and a driving target a WAITING cop walks back (P-CAR-4)
		fx.tick();
		verify(fx.rider(), never()).setMounted(anyBoolean());
		assertEquals(1, fx.log.state("parked").size());
	}

	@Test
	@DisplayName("noFlap_flickeringSighting: target driving throughout, the sighting flickering fresh / 2 s unseen / fresh: never parked")
	void noFlap_flickeringSighting() {
		Entity car = fx.convert();
		fx.carTo(car, 30.0);
		for (long ago : new long[]{2000L, 1000L, 2000L, 1000L, 2000L}) {
			fx.sightedAgo.set(ago);
			fx.fresh.set(ago == 1000L);
			fx.advance(50);
			fx.tick();
		}
		verify(fx.cars, never()).park(any(Entity.class));
		assertTrue(fx.log.state("parked").isEmpty());
		verify(fx.rider(), never()).setMounted(false);
	}

	// -- home (R5, P-CAR-4b) ---------------------------------------------------------

	@ParameterizedTest
	@EnumSource(value = CopState.class, names = {"RETURNING", "IDLE"})
	@DisplayName("home_seatedReturningOrIdle: a DRIVEN rider who turns RETURNING/IDLE: car parked and removed, setMounted(false), abandoned, no steer, never converted again")
	void home_seatedReturningOrIdle(CopState state) {
		Entity car = fx.convert();
		fx.advance(50);
		fx.tick();
		int before = fx.steers.size();
		fx.setState(fx.rider(), state);
		fx.tick();
		verify(fx.cars).park(car);
		verify(fx.cars).remove(car);
		verify(fx.rider()).setMounted(false);
		assertEquals(1, fx.log.state("abandoned").size());
		assertEquals(before, fx.steers.size());

		fx.setState(fx.rider(), CopState.PURSUING);
		fx.tick();
		verify(fx.cars, times(1)).spawn(anyString(), any(Location.class), any(UUID.class));
	}

	@Test
	@DisplayName("home_waiting_noWalkBackNoFlag: a WAITING rider who turns RETURNING: car removed, abandoned; no navigateTo, no setMounted, no park")
	void home_waiting_noWalkBackNoFlag() {
		Entity car = fx.convert();
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.tick();
		clearInvocations(fx.rider(), fx.cars);
		fx.setState(fx.rider(), CopState.RETURNING);
		fx.tick();
		verify(fx.cars).remove(car);
		verify(fx.cars, never()).park(any(Entity.class));
		verify(fx.rider(), never()).setMounted(anyBoolean());
		verify(fx.rider(), never()).navigateTo(any(Location.class));
		assertEquals(1, fx.log.state("abandoned").size());
	}

	@Test
	@DisplayName("home_sweepBetweenTicks_neverReconverted: the 1 Hz sweep ends a RETURNING rider's unit the same way, and he is never converted again")
	void home_sweepBetweenTicks_neverReconverted() {
		Entity car = fx.convert();
		fx.setState(fx.rider(), CopState.RETURNING);
		fx.sweep();
		verify(fx.cars).park(car);
		verify(fx.cars).remove(car);
		verify(fx.rider()).setMounted(false);
		assertEquals(1, fx.log.state("abandoned").size());
		fx.setState(fx.rider(), CopState.PURSUING);
		fx.tick();
		verify(fx.cars, times(1)).spawn(anyString(), any(Location.class), any(UUID.class));
	}

	// -- stall (R9, P-CAR-5) ---------------------------------------------------------

	@Test
	@DisplayName("stall_removesNeverAgain: pedalling, car moved 0.5 in 5 s: parked and removed, setMounted(false), stalled, never converted again")
	void stall_removesNeverAgain() {
		Entity car = fx.convert();
		fx.carTo(car, 27.5);
		for (int s = 1; s <= 4; s++) {
			fx.advance(1000);
			fx.creep(61);
			fx.tick();
		}
		verify(fx.cars, never()).remove(any(Entity.class));
		assertTrue(fx.log.state("stalled").isEmpty());
		fx.advance(1000);
		fx.creep(61);
		fx.tick();
		verify(fx.cars).park(car);
		verify(fx.cars).remove(car);
		verify(fx.rider()).setMounted(false);
		assertEquals(1, fx.log.state("stalled").size());
		fx.tick();
		verify(fx.cars, times(1)).spawn(anyString(), any(Location.class), any(UUID.class));
	}

	@Test
	@DisplayName("stall_progressResetsBaseline: a car that moved 2 blocks restarts the 5 s clock; it stalls 5 s after the move, not before")
	void stall_progressResetsBaseline() {
		Entity car = fx.convert();
		for (int s = 1; s <= 2; s++) {
			fx.advance(1000);
			fx.creep(61);
			fx.tick();
		}
		fx.advance(1000);
		fx.creep(61);
		fx.carTo(car, 29.0);
		fx.tick();
		for (int s = 4; s <= 7; s++) {
			fx.advance(1000);
			fx.creep(61);
			fx.tick();
		}
		verify(fx.cars, never()).remove(any(Entity.class));
		fx.advance(1000);
		fx.creep(61);
		fx.tick();
		verify(fx.cars).remove(car);
		assertEquals(1, fx.log.state("stalled").size());
	}

	@Test
	@DisplayName("stall_waitResetsBaseline (R9): every non-pedalling tick resets the baseline, so a car that brake-waited 6 s is not stalled on its first pedalling tick")
	void stall_waitResetsBaseline() {
		Entity car = fx.convert();
		fx.sightedAgo.set(0L);
		fx.carTo(car, 53.0);
		fx.advance(50);
		fx.tick();
		assertTrue(fx.lastSteer().forward());
		for (int i = 0; i < 6; i++) {
			fx.advance(400);
			fx.creep(61);
			fx.advance(600);
			fx.tick();
		}
		assertFalse(fx.lastSteer().forward());
		fx.creep(61);
		fx.advance(50);
		fx.tick();
		assertTrue(fx.lastSteer().forward());
		verify(fx.cars, never()).remove(any(Entity.class));
		assertTrue(fx.log.state("stalled").isEmpty());
	}

	// -- car gone (R10, P-CAR-13) ----------------------------------------------------

	@Test
	@DisplayName("carGone_removeThroughHeldRef (design 14 #2): an invalid car (not dead) is still removed through the held reference; DRIVEN: setMounted(false); wrecked; unit dropped")
	void carGone_removeThroughHeldRef() {
		Entity car = fx.convert();
		fx.carValid.get(car).set(false);
		fx.tick();
		verify(fx.cars).remove(car);
		verify(fx.rider()).setMounted(false);
		assertEquals(1, fx.log.state("wrecked").size());
		fx.tick();
		verify(fx.cars, times(1)).remove(car);
		verify(fx.rider(), times(1)).setMounted(false);
	}

	@Test
	@DisplayName("carGone_waiting: a parked (WAITING) car that goes invalid is removed and logged wrecked, the rider's flag untouched")
	void carGone_waiting() {
		Entity car = fx.convert();
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.tick();
		clearInvocations(fx.rider(), fx.cars);
		fx.carValid.get(car).set(false);
		fx.tick();
		verify(fx.cars).remove(car);
		verify(fx.rider(), never()).setMounted(anyBoolean());
		assertEquals(1, fx.log.state("wrecked").size());
	}

	@Test
	@DisplayName("carGone_sweep: the 1 Hz sweep also removes an invalid car")
	void carGone_sweep() {
		Entity car = fx.convert();
		fx.carValid.get(car).set(false);
		fx.sweep();
		verify(fx.cars).remove(car);
		verify(fx.rider()).setMounted(false);
		assertEquals(1, fx.log.state("wrecked").size());
	}

	// -- chase end (R11, P-CAR-8) ----------------------------------------------------

	private void endChase(String how) {
		switch (how) {
			case "groupNull" -> fx.currentGroup.set(null);
			case "groupChanged" -> fx.currentGroup.set(fx.newGroup());
			case "offline" -> fx.targetOnline.set(false);
			default -> throw new IllegalArgumentException(how);
		}
		fx.tick();
	}

	@ParameterizedTest
	@ValueSource(strings = {"groupNull", "groupChanged", "offline"})
	@DisplayName("chaseEnd_threeConditions: group null, group changed or target offline: the DRIVEN car is parked and removed and setMounted(false)")
	void chaseEnd_threeConditions(String how) {
		Entity car = fx.convert();
		endChase(how);
		verify(fx.cars).park(car);
		verify(fx.cars).remove(car);
		verify(fx.rider()).setMounted(false);
	}

	@ParameterizedTest
	@ValueSource(strings = {"groupNull", "groupChanged", "offline"})
	@DisplayName("chaseEnd_waitingNeverWritesTheFlag: a WAITING unit's chase end removes the car and never calls setMounted")
	void chaseEnd_waitingNeverWritesTheFlag(String how) {
		Entity car = fx.convert();
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.tick();
		clearInvocations(fx.rider(), fx.cars);
		endChase(how);
		verify(fx.cars).remove(car);
		verify(fx.rider(), never()).setMounted(anyBoolean());
	}

	@ParameterizedTest
	@ValueSource(strings = {"groupNull", "groupChanged", "offline"})
	@DisplayName("chaseEnd_sweep: the sweep catches copManager.groupOf(target) != unit.group and an offline target between ticks")
	void chaseEnd_sweep(String how) {
		Entity car = fx.convert();
		switch (how) {
			case "groupNull" -> fx.currentGroup.set(null);
			case "groupChanged" -> fx.currentGroup.set(fx.newGroup());
			default -> fx.targetOnline.set(false);
		}
		fx.sweep();
		verify(fx.cars).remove(car);
		verify(fx.rider()).setMounted(false);
	}

	@Test
	@DisplayName("chaseEnd_riderInvalid: a rider whose body is gone ends the unit and removes the car")
	void chaseEnd_riderInvalid() {
		Entity car = fx.convert();
		fx.invalidate(fx.rider());
		fx.tick();
		verify(fx.cars).remove(car);
	}

	@Test
	@DisplayName("chaseEnd_riderChangedGroup: a rider moved to another group ends the unit and removes the car")
	void chaseEnd_riderChangedGroup() {
		Entity car = fx.convert();
		fx.copGroup.get(fx.rider()).set(fx.newGroup());
		fx.tick();
		verify(fx.cars).remove(car);
		verify(fx.rider()).setMounted(false);
	}

	// -- sweep, reload, isolation, trails, death -------------------------------------

	@Test
	@DisplayName("endAll_keepsTask: endAll removes every car and clears tried and trails; the sweep task is scheduled once and survives it")
	void endAll_keepsTask() {
		fx.cop(11, CopState.PURSUING);
		Entity first = fx.convert();
		fx.carTo(first, 2);
		fx.tick();
		Entity second = fx.car();
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.tick();
		fx.units.start();
		fx.units.endAll();
		fx.units.start();
		verify(fx.cars).park(first);
		verify(fx.cars).park(second);
		verify(fx.cars).remove(first);
		verify(fx.cars).remove(second);
		verify(fx.rider(), times(1)).setMounted(false);
		verify(fx.cops.get(1), times(1)).setMounted(false);
		verify(fx.scheduler, times(1)).runTaskTimer(eq(fx.plugin), any(Runnable.class), eq(20L), eq(20L));

		fx.setState(fx.rider(), CopState.PURSUING);
		fx.tick();
		verify(fx.cars, times(2)).spawn(anyString(), any(Location.class), any(UUID.class));
		fx.driveTo(120, 200);
		fx.tick();
		Entity third = fx.car();
		verify(fx.cars, times(3)).spawn(anyString(), any(Location.class), any(UUID.class));
		assertNotSame(first, second);
		assertNotSame(second, third);
		assertNotSame(first, third);
		fx.currentGroup.set(null);
		fx.sweepTask().run();
		verify(fx.cars).remove(third);
	}

	@Test
	@DisplayName("isolation_otherTarget: another wanted player's tick never touches these units")
	void isolation_otherTarget() {
		fx.convert();
		fx.advance(50);
		fx.tick();
		clearInvocations(fx.cars);
		Player other = fx.player("Bystander");
		fx.units.tick(other, null);
		verifyNoInteractions(fx.cars);
	}

	@Test
	@DisplayName("trailWriter_noGroup: car moves of a player with no cop group are not sampled, so no conversion later")
	void trailWriter_noGroup() {
		fx.currentGroup.set(null);
		fx.chase();
		fx.currentGroup.set(fx.group);
		fx.tick();
		verifyNoSpawn();
	}

	@Test
	@DisplayName("trailWriter_forget: forget(id) drops the trail (quit)")
	void trailWriter_forget() {
		fx.chase();
		fx.units.forget(fx.targetId);
		fx.tick();
		verifyNoSpawn();
	}

	@Test
	@DisplayName("trailWriter_sweepDropsGrouplessTrails: the sweep drops the trail of a player with no group")
	void trailWriter_sweepDropsGrouplessTrails() {
		fx.chase();
		fx.currentGroup.set(null);
		fx.sweep();
		fx.currentGroup.set(fx.group);
		fx.tick();
		verifyNoSpawn();
	}

	@Test
	@DisplayName("deathStub_c3a (flipped by C3b, W4): a DRIVEN cop's death parks the car and FREES it (no remove, one freed line, unit dropped); a cop with no unit does nothing")
	void deathStub_c3a() {
		Entity car = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		verify(fx.cars).park(car);
		verify(fx.cars, never()).remove(any(Entity.class));
		verify(fx.rider()).setMounted(false);
		assertEquals(1, fx.log.state("freed").size());
		assertTrue(fx.log.state("abandoned").isEmpty());
		fx.tick();
		verify(fx.cars, never()).remove(any(Entity.class));

		clearInvocations(fx.cars);
		verifyNoInteractions(fx.cars);
		fx.units.onDriverDeath(fx.cop(5, CopState.PURSUING));
		verifyNoInteractions(fx.cars);
	}

	@Test
	@DisplayName("deathStub_c3a_waiting (flipped by C3b, W4): a WAITING cop's death frees the car: no park, no remove, never a flag write, one freed line")
	void deathStub_c3a_waiting() {
		Entity car = fx.convert();
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.tick();
		clearInvocations(fx.rider(), fx.cars);
		fx.units.onDriverDeath(fx.rider());
		verify(fx.cars, never()).remove(car);
		verify(fx.cars, never()).park(any(Entity.class));
		verify(fx.rider(), never()).setMounted(anyBoolean());
		assertEquals(1, fx.log.state("freed").size());
		assertTrue(fx.log.state("abandoned").isEmpty());
	}

	// -- gate-fix r1 W1-TEST-COPS: post-merge items 3, 4 and 6 --------------------------------------------------------

	@Test
	@DisplayName("trailWriter_npcDriverHasNoGroup (item 3): a CarMoveEvent naming an NPC body (no cop group) samples nothing, so he never feeds a trail")
	void trailWriter_npcDriverHasNoGroup() {
		Player npc = fx.npcPlayer("Officer");
		UUID npcId = npc.getUniqueId();
		double x = 0;
		while (x < 60) {
			x = Math.min(x + 3.0, 60);
			fx.advance(200);
			fx.targetPos[0] = x;
			fx.units.onCarMove(npc, new Location(fx.world, x, 64, 0));
		}
		// had the car moves been sampled, this player would now be a chase target with a trail 60 blocks long
		doReturn(fx.group).when(fx.copManager).groupOf(npcId);
		fx.units.tick(npc, fx.group);
		verifyNoSpawn();
		fx.units.start();
		fx.sweepTask().run();
		verifyNoSpawn();
	}

	@Test
	@DisplayName("noConvert_transportingEscort (item 4): a TransportService escort (TRANSPORTING, no group) beside the trail is never converted, even when listed in the chase's cops")
	void noConvert_transportingEscort() {
		fx.chase();
		fx.invalidate(fx.rider());
		CopNpc escort = fx.cop(27, CopState.TRANSPORTING);
		fx.copGroup.get(escort).set(null);
		fx.tick();
		verifyNoSpawn();
		verify(fx.cars, never()).seat(any(Entity.class), any(LivingEntity.class));
		verify(escort, never()).setMounted(anyBoolean());
		assertTrue(fx.log.state("spawned").isEmpty());
		fx.setState(escort, CopState.PURSUING);
		fx.tick();
		verify(fx.cars).spawn(anyString(), any(Location.class), any(UUID.class));
	}

	@Test
	@DisplayName("endAll_afterGadgetGone (item 6): the gadget destroyed every car first; endAll still completes, removes each car through its held reference and clears its state")
	void endAll_afterGadgetGone() {
		CopNpc second = fx.cop(11, CopState.PURSUING);
		CopNpc third = fx.cop(12, CopState.PURSUING);
		Entity waiting = fx.convert();
		fx.carTo(waiting, 2);
		fx.tick();
		Entity freed = fx.car();
		fx.units.onDriverDeath(second);
		fx.carTo(freed, 2);
		fx.tick();
		Entity driven = fx.car();
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.tick();
		assertEquals(3, fx.carsMade.size(), "scene: a waiting car, a freed car and a driven car");
		assertEquals(1, fx.log.state("freed").size());
		clearInvocations(fx.cars);
		for (Entity car : List.of(waiting, freed, driven)) {
			fx.carValid.get(car).set(false);
		}

		assertDoesNotThrow(fx.units::endAll);

		verify(fx.cars).remove(waiting);
		verify(fx.cars).remove(freed);
		verify(fx.cars).remove(driven);
		verify(fx.cars).park(driven);
		verify(fx.cars, never()).park(waiting);
		verify(third).setMounted(false);

		clearInvocations(fx.cars);
		fx.tick();
		fx.units.start();
		fx.sweepTask().run();
		verify(fx.cars, never()).remove(any(Entity.class));
		verify(fx.cars, never()).spawn(anyString(), any(Location.class), any(UUID.class));
	}

	@Test
	@DisplayName("endAll_gadgetBeanAbsent (item 6): with the NpcCars bean gone entirely, endAll throws nothing and still clears the units")
	void endAll_gadgetBeanAbsent() {
		fx.cop(11, CopState.PURSUING);
		fx.convert();
		fx.carsPresent.set(false);
		assertDoesNotThrow(fx.units::endAll);
		fx.carsPresent.set(true);
		clearInvocations(fx.cars);
		fx.tick();
		verify(fx.cars, never()).remove(any(Entity.class));
		verify(fx.cars, never()).park(any(Entity.class));
	}
}

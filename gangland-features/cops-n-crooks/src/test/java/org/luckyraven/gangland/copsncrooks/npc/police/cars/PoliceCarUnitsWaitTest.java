package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.luckyraven.gangland.copsncrooks.npc.police.config.PoliceCarSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 0.23.1 lane C3b (police-cars-wait): a cop who got out of his police car walks back and re-seats in the same car
 * (P-CAR-4), the horse unit's claim on a waiting car cop drops the car (W1), a dead cop's car is freed, locked and
 * stealable, and expires (P-CAR-6, W4-W8). The scene numbers (trail every 3 blocks at 200 ms, car spawned on x=27,
 * clock T0+4000 after {@code chase()}) are in {@link PoliceCarFixture}. Every unit is built through the PUBLIC
 * constructor.
 */
@DisplayName("PoliceCarUnits (C3b: remount, taken by the horse, freed car, stolen, expiry)")
class PoliceCarUnitsWaitTest {

	private static final Pattern CAR_ID = Pattern.compile("car=(\\d+)");

	private PoliceCarFixture fx;

	@BeforeEach
	void setUp() {
		fx = new PoliceCarFixture();
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	private static PoliceCarSettings withRemount(double radius) {
		PoliceCarSettings d = PoliceCarSettings.DEFAULT;
		return new PoliceCarSettings(d.enabled(), d.minLevel(), d.carType(), d.maxPerChase(), d.bailDistance(), radius,
		                             d.freeCarSeconds());
	}

	private static PoliceCarSettings withFree(int seconds) {
		PoliceCarSettings d = PoliceCarSettings.DEFAULT;
		return new PoliceCarSettings(d.enabled(), d.minLevel(), d.carType(), d.maxPerChase(), d.bailDistance(),
		                             d.remountRadius(), seconds);
	}

	private static PoliceCarSettings withCap(int maxPerChase) {
		PoliceCarSettings d = PoliceCarSettings.DEFAULT;
		return new PoliceCarSettings(d.enabled(), d.minLevel(), d.carType(), maxPerChase, d.bailDistance(),
		                             d.remountRadius(), d.freeCarSeconds());
	}

	/** Converts the rider, sets him down in {@code finalState} (parked, WAITING), clears the recorded calls; returns the car. */
	private Entity waiting(CopState finalState) {
		Entity car = fx.convert();
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.tick();
		fx.setState(fx.rider(), finalState);
		clearInvocations(fx.rider(), fx.cars);
		return car;
	}

	private void riderAt(double x) {
		fx.copLoc.get(fx.rider())[0] = new Location(fx.world, x, 64, 0);
	}

	private static String carId(String line) {
		Matcher m = CAR_ID.matcher(line);
		assertTrue(m.find(), line);
		return m.group(1);
	}

	private void verifyNoSeat() {
		verify(fx.cars, never()).seat(any(Entity.class), any(LivingEntity.class));
	}

	// -- remount (W2, P-CAR-4) -----------------------------------------------------------

	@ParameterizedTest
	@EnumSource(value = CopState.class, names = {"PURSUING", "COMBAT"})
	@DisplayName("remount_allConditions_sameCar: walks to the car 12 blocks away, seats at 2.5 blocks, DRIVEN again in the same car, then steers")
	void remount_allConditions_sameCar(CopState state) {
		Entity car = waiting(state);
		riderAt(39);
		fx.tick();
		ArgumentCaptor<Location> to = ArgumentCaptor.forClass(Location.class);
		verify(fx.rider()).navigateTo(to.capture());
		assertEquals(27.0, to.getValue().getX(), 0.01);
		verifyNoSeat();
		verify(fx.rider(), never()).setMounted(anyBoolean());

		riderAt(29.5);
		fx.advance(50);
		fx.tick();
		verify(fx.cars).seat(car, fx.body(fx.rider()));
		verify(fx.rider()).setMounted(true);
		List<String> remounted = fx.log.state("remounted");
		assertEquals(1, remounted.size());
		assertEquals(carId(fx.log.state("parked").get(0)), carId(remounted.get(0)));

		int before = fx.steers.size();
		fx.advance(50);
		fx.tick();
		assertEquals(before + 1, fx.steers.size());
		assertEquals(car, fx.lastSteer().car());
		assertTrue(fx.lastSteer().forward());
		assertTrue(fx.lastSteer().path().stream().allMatch(l -> l.getX() > 27.0), "the cursor is at the car: no point behind it");
	}

	@Test
	@DisplayName("remount_cursorAtCar: the car stood 12 blocks further on while he walked: after the re-seat the path holds only points ahead of the car")
	void remount_cursorAtCar() {
		Entity car = waiting(CopState.PURSUING);
		fx.carTo(car, 39.0);
		riderAt(38.0);
		fx.tick();
		verify(fx.rider()).setMounted(true);
		fx.advance(50);
		fx.tick();
		assertTrue(fx.lastSteer().forward());
		assertTrue(fx.lastSteer().path().stream().allMatch(l -> l.getX() > 39.0));
	}

	@Test
	@DisplayName("remount_cursorBackwardLeg: the car stood BEHIND the old cursor (x=15, cursor at x=27): after the re-seat the first steer point is x=18, not x=30")
	void remount_cursorBackwardLeg() {
		Entity car = waiting(CopState.PURSUING);
		fx.carTo(car, 15.0);
		riderAt(14.0);
		fx.tick();
		verify(fx.rider()).setMounted(true);
		fx.advance(50);
		fx.tick();
		assertTrue(fx.lastSteer().forward());
		assertEquals(18.0, fx.lastSteer().path().get(0).getX(), 0.01,
		             "the cursor was reset to the point nearest the car; a stale cursor would start at x=30");
	}

	@ParameterizedTest
	@ValueSource(strings = {"notDriving", "noFreshSighting", "carFar", "radiusZero", "handler", "otherWorld", "cuffing"})
	@DisplayName("remount_blocked_eachCondition: one missing condition never calls navigateTo, seat or setMounted; the condition back, he walks")
	void remount_blocked_eachCondition(String how) {
		waiting(how.equals("cuffing") ? CopState.CUFFING : CopState.PURSUING);
		riderAt(39);
		switch (how) {
			case "notDriving" -> fx.advance(2500);
			case "noFreshSighting" -> fx.fresh.set(false);
			case "carFar" -> riderAt(57);
			case "radiusZero" -> fx.settings.set(withRemount(0.0));
			case "handler" -> fx.handlers.add(fx.rider());
			case "otherWorld" -> fx.copLoc.get(fx.rider())[0] = new Location(mock(World.class), 39, 64, 0);
			case "cuffing" -> {
			}
			default -> throw new IllegalArgumentException(how);
		}
		fx.tick();
		fx.advance(50);
		fx.tick();
		verify(fx.rider(), never()).navigateTo(any(Location.class));
		verifyNoSeat();
		verify(fx.rider(), never()).setMounted(anyBoolean());
		assertTrue(fx.log.state("remounted").isEmpty());

		switch (how) {
			case "notDriving" -> fx.creep(61);
			case "noFreshSighting" -> fx.fresh.set(true);
			case "carFar", "otherWorld" -> riderAt(39);
			case "radiusZero" -> fx.settings.set(withRemount(24.0));
			case "handler" -> fx.handlers.remove(fx.rider());
			case "cuffing" -> fx.setState(fx.rider(), CopState.PURSUING);
			default -> throw new IllegalArgumentException(how);
		}
		fx.tick();
		verify(fx.rider(), times(1)).navigateTo(any(Location.class));
		verifyNoSeat();
	}

	@Test
	@DisplayName("remount_seatFalse_noLog: seat returns false: still WAITING, setMounted never called, no log, he tries again next tick")
	void remount_seatFalse_noLog() {
		Entity car = waiting(CopState.PURSUING);
		riderAt(29.5);
		fx.seatWorks.set(false);
		fx.tick();
		fx.advance(50);
		fx.tick();
		verify(fx.cars, times(2)).seat(car, fx.body(fx.rider()));
		verify(fx.rider(), never()).setMounted(anyBoolean());
		assertTrue(fx.log.state("remounted").isEmpty());

		fx.seatWorks.set(true);
		fx.tick();
		verify(fx.rider()).setMounted(true);
		assertEquals(1, fx.log.state("remounted").size());
	}

	@Test
	@DisplayName("outOfRadius_keepsWaiting_silent: car 30 blocks away for 20 ticks: no log, no remove, unit kept, he walks once back inside the radius")
	void outOfRadius_keepsWaiting_silent() {
		Entity car = waiting(CopState.PURSUING);
		riderAt(57);
		int lines = fx.log.lines.size();
		for (int i = 0; i < 20; i++) {
			fx.advance(50);
			fx.tick();
		}
		assertEquals(lines, fx.log.lines.size());
		verify(fx.cars, never()).remove(any(Entity.class));
		verify(fx.rider(), never()).navigateTo(any(Location.class));

		riderAt(39);
		fx.tick();
		verify(fx.rider()).navigateTo(any(Location.class));
		verify(fx.cars, never()).remove(car);
	}

	@Test
	@DisplayName("remount_nullWorld: a car standing in no world is never walked to and never throws; with its world back he walks")
	void remount_nullWorld() {
		Entity car = waiting(CopState.PURSUING);
		riderAt(29.5);
		fx.carToNullWorld(car);
		assertDoesNotThrow(() -> {
			fx.tick();
			fx.tick();
		});
		verify(fx.rider(), never()).navigateTo(any(Location.class));
		verifyNoSeat();

		fx.carAt.get(car)[0] = new Location(fx.world, 27, 64, 0);
		fx.tick();
		verify(fx.rider()).setMounted(true);
	}

	@Test
	@DisplayName("remount_resetsStallBaseline: after a 10 s wait the first pedalling tick is not a stall (baseline reset to now and the car spot)")
	void remount_resetsStallBaseline() {
		Entity car = waiting(CopState.PURSUING);
		fx.advance(10_000);
		fx.creep(61);
		riderAt(27);
		fx.tick();
		verify(fx.rider()).setMounted(true);
		fx.advance(50);
		fx.creep(61);
		fx.tick();
		verify(fx.cars, never()).remove(any(Entity.class));
		assertTrue(fx.lastSteer().forward());
		assertTrue(fx.log.state("stalled").isEmpty());

		fx.advance(5000);
		fx.creep(61);
		fx.tick();
		verify(fx.cars).remove(car);
		assertEquals(1, fx.log.state("stalled").size());
	}

	@Test
	@DisplayName("noFlap_crawlingTarget: a crawling target (a sample every 200 ms, a kept point every 3 s): one parked and one remounted, never a loop")
	void noFlap_crawlingTarget() {
		Entity car = fx.convert();
		fx.carTo(car, 60.0);
		fx.sightedAgo.set(5000L);
		fx.fresh.set(false);
		fx.creep(60.2);
		fx.tick();
		assertEquals(1, fx.log.state("parked").size());
		clearInvocations(fx.rider());

		fx.sightedAgo.set(1000L);
		fx.fresh.set(true);
		double tx = 60.0;
		for (int i = 0; i < 50; i++) {
			fx.advance(200);
			tx += 0.2;
			fx.targetPos[0] = tx;
			fx.units.onCarMove(fx.target, new Location(fx.world, tx, 64, 0));
			fx.carTo(car, tx - 1);
			riderAt(tx - 1);
			fx.tick();
		}
		assertEquals(1, fx.log.state("parked").size());
		assertEquals(1, fx.log.state("remounted").size());
		verify(fx.rider(), times(1)).setMounted(true);
		verify(fx.rider(), never()).setMounted(false);
	}

	// -- taken by the horse unit (W1) ----------------------------------------------------

	@Test
	@DisplayName("takenByHorse_isMounted: a WAITING rider who is mounted (the horse unit seated him): car removed, abandoned; no navigateTo, seat, setMounted")
	void takenByHorse_isMounted() {
		Entity car = waiting(CopState.PURSUING);
		fx.copSeated.get(fx.rider()).set(true);
		fx.tick();
		verify(fx.cars).remove(car);
		verify(fx.cars, never()).park(any(Entity.class));
		verifyNoSeat();
		verify(fx.rider(), never()).navigateTo(any(Location.class));
		verify(fx.rider(), never()).setMounted(anyBoolean());
		assertEquals(1, fx.log.state("abandoned").size());
		fx.tick();
		verify(fx.cars, times(1)).remove(car);
	}

	@Test
	@DisplayName("takenByHorse_horseOf: isMounted false but horseOf true (his horse waits): the same, and the car is not re-entered")
	void takenByHorse_horseOf() {
		Entity car = waiting(CopState.PURSUING);
		fx.horses.add(fx.rider());
		fx.tick();
		verify(fx.cars).remove(car);
		verifyNoSeat();
		verify(fx.rider(), never()).navigateTo(any(Location.class));
		verify(fx.rider(), never()).setMounted(anyBoolean());
		assertEquals(1, fx.log.state("abandoned").size());
	}

	@Test
	@DisplayName("takenByHorse_returningAndHorse: a RETURNING WAITING rider who also has a horse: exactly one abandoned line and one remove (the home path wins, W1 adds nothing)")
	void takenByHorse_returningAndHorse() {
		Entity car = waiting(CopState.RETURNING);
		fx.copSeated.get(fx.rider()).set(true);
		fx.horses.add(fx.rider());
		fx.tick();
		fx.tick();
		verify(fx.cars, times(1)).remove(car);
		verify(fx.cars, never()).park(any(Entity.class));
		verify(fx.rider(), never()).setMounted(anyBoolean());
		assertEquals(1, fx.log.state("abandoned").size());
	}

	// -- a cop dies (W4, P-CAR-6) --------------------------------------------------------

	@Test
	@DisplayName("death_driven_freed: a DRIVEN cop dies: park(car), the car is NOT removed, one freed line, the unit leaves the chase count")
	void death_driven_freed() {
		fx.settings.set(withCap(1));
		fx.cop(11, CopState.PURSUING);
		Entity car = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		verify(fx.cars).park(car);
		verify(fx.cars, never()).remove(any(Entity.class));
		assertEquals(1, fx.log.state("freed").size());
		assertTrue(fx.log.state("abandoned").isEmpty());

		fx.carTo(car, -30);
		fx.tick();
		verify(fx.cars, times(2)).spawn(anyString(), any(Location.class), any(UUID.class));
	}

	@Test
	@DisplayName("death_waiting_freed: a WAITING cop dies: no park, no remove, no flag write, one freed line")
	void death_waiting_freed() {
		Entity car = waiting(CopState.CUFFING);
		fx.units.onDriverDeath(fx.rider());
		verify(fx.cars, never()).park(any(Entity.class));
		verify(fx.cars, never()).remove(any(Entity.class));
		verify(fx.rider(), never()).setMounted(anyBoolean());
		assertEquals(1, fx.log.state("freed").size());
		assertEquals(car, fx.car());
	}

	@Test
	@DisplayName("death_twice_noChange: the second onDriverDeath of one death: no second park, no second freed line, freedAt kept (expiry at the first death + 120 s)")
	void death_twice_noChange() {
		Entity car = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		fx.advance(60_000);
		fx.units.onDriverDeath(fx.rider());
		verify(fx.cars, times(1)).park(car);
		assertEquals(1, fx.log.state("freed").size());

		fx.advance(59_000);
		fx.sweep();
		verify(fx.cars, never()).remove(any(Entity.class));
		fx.advance(1000);
		fx.sweep();
		verify(fx.cars).remove(car);
	}

	@Test
	@DisplayName("death_noUnit_ignored: a cop who never drove a police car dies: nothing at all")
	void death_noUnit_ignored() {
		Entity car = fx.convert();
		clearInvocations(fx.cars);
		fx.units.onDriverDeath(fx.cop(5, CopState.PURSUING));
		verify(fx.cars, never()).park(any(Entity.class));
		verify(fx.cars, never()).remove(any(Entity.class));
		assertTrue(fx.log.state("freed").isEmpty());
		fx.units.onDriverDeath(fx.rider());
		assertEquals(1, fx.log.state("freed").size());
		assertEquals(car, fx.car());
	}

	// -- a freed car: thief, expiry, invalid (W5, W6) --------------------------------------

	@Test
	@DisplayName("freed_thief_stolen: a live valid Player without NPC metadata sits in the freed car: one stolen line naming him, never removed while he sits in it, removed Free_Car_Seconds after he left it")
	void freed_thief_stolen() {
		Entity car = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		clearInvocations(fx.cars);
		fx.passengers(car, fx.thief("Joyrider"));
		fx.sweep();
		assertEquals(1, fx.log.matching("POLICE_CAR Joyrider .* state=stolen at=.*").size());
		fx.sweep();
		fx.advance(200_000);
		fx.sweep();
		assertEquals(1, fx.log.state("stolen").size());
		verify(fx.cars, never()).remove(any(Entity.class));

		fx.passengers(car);
		fx.advance(119_000);
		fx.sweep();
		verify(fx.cars, never()).remove(any(Entity.class));
		fx.advance(1000);
		fx.sweep();
		verify(fx.cars).remove(car);
		assertEquals(1, fx.log.state("expired").size());
	}

	@Test
	@DisplayName("freed_npcPassenger_notThief: a Player WITH the NPC metadata (a Citizens body) is not a thief; the car expires after 120 s")
	void freed_npcPassenger_notThief() {
		Entity car = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		clearInvocations(fx.cars);
		fx.passengers(car, fx.npcPlayer("Marshal"));
		fx.sweep();
		assertTrue(fx.log.state("stolen").isEmpty());
		fx.advance(120_000);
		fx.sweep();
		verify(fx.cars).remove(car);
		assertEquals(1, fx.log.state("expired").size());
	}

	@Test
	@DisplayName("freed_deadPlayerPassenger_notThief (design 14 #3): a dead invalid Player without NPC metadata is not a thief; the car expires")
	void freed_deadPlayerPassenger_notThief() {
		Entity car = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		clearInvocations(fx.cars);
		fx.passengers(car, fx.dyingPlayer("Falling"));
		fx.sweep();
		assertTrue(fx.log.state("stolen").isEmpty());
		fx.advance(120_000);
		fx.sweep();
		verify(fx.cars).remove(car);
	}

	@Test
	@DisplayName("freed_deadOnlyPlayerPassenger_notThief (W5 conjunct): a Player that is dead but still valid is not a thief; the car expires")
	void freed_deadOnlyPlayerPassenger_notThief() {
		Entity car = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		clearInvocations(fx.cars);
		fx.passengers(car, fx.deadValidPlayer("Dead"));
		fx.sweep();
		assertTrue(fx.log.state("stolen").isEmpty());
		fx.advance(120_000);
		fx.sweep();
		verify(fx.cars).remove(car);
	}

	@Test
	@DisplayName("freed_invalidOnlyPlayerPassenger_notThief (W5 conjunct): a Player that is alive but invalid is not a thief; the car expires")
	void freed_invalidOnlyPlayerPassenger_notThief() {
		Entity car = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		clearInvocations(fx.cars);
		fx.passengers(car, fx.invalidLivePlayer("Gone"));
		fx.sweep();
		assertTrue(fx.log.state("stolen").isEmpty());
		fx.advance(120_000);
		fx.sweep();
		verify(fx.cars).remove(car);
	}

	@Test
	@DisplayName("freed_nonPlayerPassenger_notThief: a non-player entity in the car is not a thief; the car expires")
	void freed_nonPlayerPassenger_notThief() {
		Entity car = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		clearInvocations(fx.cars);
		fx.passengers(car, mock(Entity.class));
		fx.sweep();
		assertTrue(fx.log.state("stolen").isEmpty());
		fx.advance(120_000);
		fx.sweep();
		verify(fx.cars).remove(car);
	}

	@Test
	@DisplayName("freed_ttl_expired: no thief, 119 s after the death nothing, at 120 s remove(car) once and one expired line")
	void freed_ttl_expired() {
		Entity car = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		fx.advance(119_000);
		fx.sweep();
		verify(fx.cars, never()).remove(any(Entity.class));
		assertTrue(fx.log.state("expired").isEmpty());
		fx.advance(1000);
		fx.sweep();
		verify(fx.cars).remove(car);
		assertEquals(1, fx.log.state("expired").size());
		fx.advance(5000);
		fx.sweep();
		verify(fx.cars, times(1)).remove(car);
	}

	@Test
	@DisplayName("freed_ttl_usesSettings: Free_Car_Seconds is read per use: 30 s expires a car that would wait 120 s by default")
	void freed_ttl_usesSettings() {
		fx.settings.set(withFree(30));
		Entity car = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		fx.advance(29_000);
		fx.sweep();
		verify(fx.cars, never()).remove(any(Entity.class));
		fx.advance(1000);
		fx.sweep();
		verify(fx.cars).remove(car);
	}

	@Test
	@DisplayName("freed_invalid_removedThroughHeldRef (design 14 #2): an invalid (not dead) freed car is removed through the held reference, once, no expired line")
	void freed_invalid_removedThroughHeldRef() {
		Entity car = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		clearInvocations(fx.cars);
		fx.carValid.get(car).set(false);
		fx.sweep();
		verify(fx.cars).remove(car);
		fx.sweep();
		verify(fx.cars, times(1)).remove(car);
		assertTrue(fx.log.state("expired").isEmpty());
	}

	@Test
	@DisplayName("freed_noGadget_sweepSkips: with the gadget module gone the sweep neither throws nor loses the freed car; with it back the car expires")
	void freed_noGadget_sweepSkips() {
		Entity car = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		clearInvocations(fx.cars);
		fx.carsPresent.set(false);
		fx.advance(200_000);
		assertDoesNotThrow(fx::sweep);
		verify(fx.cars, never()).remove(any(Entity.class));
		fx.carsPresent.set(true);
		fx.sweep();
		verify(fx.cars).remove(car);
	}

	@Test
	@DisplayName("waiting_thief_stolen: a WAITING car with a thief passenger leaves the chase: one stolen line, the cop's flag untouched, the chase end never removes it under him")
	void waiting_thief_stolen() {
		Entity car = waiting(CopState.CUFFING);
		fx.passengers(car, fx.thief("Joyrider"));
		fx.sweep();
		assertEquals(1, fx.log.matching("POLICE_CAR Joyrider .* state=stolen at=.*").size());
		verify(fx.rider(), never()).setMounted(anyBoolean());
		verify(fx.cars, never()).remove(any(Entity.class));
		verify(fx.cars, never()).park(any(Entity.class));

		fx.currentGroup.set(null);
		fx.tick();
		fx.sweep();
		verify(fx.cars, never()).remove(any(Entity.class));
		assertTrue(fx.log.state("abandoned").isEmpty());
	}

	// -- chase end, endAll, cap (W7, W8) ------------------------------------------------

	@ParameterizedTest
	@ValueSource(strings = {"groupNull", "groupChanged", "offline"})
	@DisplayName("freedGoesWithTheChase: a chase end removes the dead cop's car at the next sweep, once; endAll and later sweeps find nothing left")
	void freedGoesWithTheChase(String how) {
		Entity car = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		clearInvocations(fx.cars);
		switch (how) {
			case "groupNull" -> fx.currentGroup.set(null);
			case "groupChanged" -> fx.currentGroup.set(fx.newGroup());
			default -> fx.targetOnline.set(false);
		}
		fx.tick();
		fx.sweep();
		verify(fx.cars, times(1)).remove(car);

		fx.units.endAll();
		verify(fx.cars, times(1)).remove(car);
		fx.advance(200_000);
		fx.sweep();
		verify(fx.cars, times(1)).remove(car);
		assertTrue(fx.log.state("expired").isEmpty());
	}

	@Test
	@DisplayName("endAll_removesDrivenWaitingAndFreed: endAll removes a DRIVEN, a WAITING and a freed car")
	void endAll_removesDrivenWaitingAndFreed() {
		fx.cop(11, CopState.PURSUING);
		fx.cop(12, CopState.PURSUING);
		Entity freed = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		fx.carTo(freed, -30);
		fx.tick();
		Entity parked = fx.car();
		fx.setState(fx.cops.get(1), CopState.CUFFING);
		fx.tick();
		fx.carTo(parked, -30);
		fx.tick();
		Entity driven = fx.car();
		assertEquals(3, new java.util.HashSet<>(List.of(freed, parked, driven)).size(), "three distinct cars");
		clearInvocations(fx.cars);
		fx.units.endAll();
		verify(fx.cars).remove(freed);
		verify(fx.cars).remove(parked);
		verify(fx.cars).remove(driven);
	}

	@Test
	@DisplayName("freed_notInCap: one freed + one DRIVEN with Max_Per_Chase 2: a further conversion is still allowed")
	void freed_notInCap() {
		fx.settings.set(withCap(2));
		fx.cop(11, CopState.PURSUING);
		fx.cop(12, CopState.PURSUING);
		Entity freed = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		fx.carTo(freed, -30);
		fx.tick();
		fx.carTo(fx.car(), 2);
		fx.tick();
		verify(fx.cars, times(3)).spawn(anyString(), any(Location.class), any(UUID.class));
		assertEquals(1, fx.log.state("freed").size());
		fx.carTo(fx.car(), -30);
		fx.tick();
		verify(fx.cars, times(3)).spawn(anyString(), any(Location.class), any(UUID.class));
	}
}

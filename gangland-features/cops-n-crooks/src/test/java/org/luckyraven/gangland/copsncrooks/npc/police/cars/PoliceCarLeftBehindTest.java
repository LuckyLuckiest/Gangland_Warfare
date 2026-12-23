package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.luckyraven.gangland.copsncrooks.npc.police.config.PoliceCarSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.24.0 tuning: a police car never outlives its use. Every way one was left standing until a restart, each asked of the
 * gadget module's own books ({@link PoliceCarFixture#carsHeld}), because the bug was a car it still held that the units
 * had forgotten. The scene is in {@link PoliceCarFixture}; Free_Car_Seconds is the default 120.
 */
@DisplayName("PoliceCarUnits: no police car is left behind")
class PoliceCarLeftBehindTest {

	private static final long FREE_MS = 120_000L;

	private PoliceCarFixture fx;

	@BeforeEach
	void setUp() {
		fx = new PoliceCarFixture();
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	private boolean standing(Entity car) {
		return fx.carsHeld.contains(car);
	}

	/** The rider got out: his car stands and waits for him. */
	private Entity waiting() {
		Entity car = fx.convert();
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.tick();
		return car;
	}

	/** The rider died: his car stands. */
	private Entity freed() {
		Entity car = fx.convert();
		fx.units.onDriverDeath(fx.rider());
		return car;
	}

	private void endChase(String how) {
		switch (how) {
			case "groupNull" -> fx.currentGroup.set(null);
			case "groupChanged" -> fx.currentGroup.set(fx.newGroup());
			case "offline" -> fx.targetOnline.set(false);
			case "wantedCleared" -> fx.level.set(0);
			default -> throw new IllegalArgumentException(how);
		}
	}

	// -- a car a player took -------------------------------------------------------------

	@Test
	@DisplayName("partsAboard_noThief: the parts of the car's model on the cart are no thief, and they do not hide one")
	void partsAboard_noThief() {
		Entity part = mock(Entity.class);
		Entity car  = freed();
		fx.passengers(car, part, fx.thief("Joyrider"), part);
		fx.advance(FREE_MS);
		fx.sweep();
		assertTrue(standing(car), "a player sits behind a part");

		fx.passengers(car, part, part);
		fx.advance(FREE_MS);
		fx.sweep();
		assertFalse(standing(car), "nobody is in it");
	}

	@ParameterizedTest
	@ValueSource(strings = {"waiting", "freed"})
	@DisplayName("taken_leftAgain_removed: a player sat in a waiting (a) or a dead cop's (b) car and got out: gone 120 s later, not before")
	void taken_leftAgain_removed(String how) {
		Entity car = how.equals("waiting") ? waiting() : freed();
		fx.passengers(car, fx.thief("Joyrider"));
		fx.sweep();
		fx.passengers(car);
		fx.advance(FREE_MS - 1);
		fx.sweep();
		assertTrue(standing(car), "still inside Free_Car_Seconds");
		fx.advance(1);
		fx.sweep();
		assertFalse(standing(car), "nobody sat in it for Free_Car_Seconds");
		assertEquals(1, fx.log.state("expired").size());
	}

	@Test
	@DisplayName("taken_backIn_stopsTheClock: he gets back in after 100 s: the 120 s start again when he leaves it the second time")
	void taken_backIn_stopsTheClock() {
		Entity car = freed();
		fx.passengers(car, fx.thief("Joyrider"));
		fx.sweep();
		fx.passengers(car);
		fx.advance(100_000);
		fx.sweep();
		fx.passengers(car, fx.thief("Joyrider"));
		fx.sweep();
		fx.advance(500_000);
		fx.sweep();
		assertTrue(standing(car), "nothing happens to it while he sits in it");
		fx.passengers(car);
		fx.advance(100_000);
		fx.sweep();
		assertTrue(standing(car), "a new clock runs");
		fx.advance(20_000);
		fx.sweep();
		assertFalse(standing(car));
		assertEquals(1, fx.log.state("stolen").size(), "one stolen line for one car");
	}

	@ParameterizedTest
	@ValueSource(strings = {"groupNull", "groupChanged", "offline", "wantedCleared"})
	@DisplayName("taken_chaseOver_keepsItsOwnClock: a taken car is no part of the chase any more: the chase end neither removes it nor stops its clock")
	void taken_chaseOver_keepsItsOwnClock(String how) {
		Entity car = waiting();
		fx.passengers(car, fx.thief("Joyrider"));
		fx.sweep();
		fx.passengers(car);
		endChase(how);
		fx.sweep();
		assertTrue(standing(car));
		fx.advance(FREE_MS);
		fx.sweep();
		assertFalse(standing(car));
	}

	@Test
	@DisplayName("taken_unloaded_removed: a taken car lost with its chunk is let go through the held reference")
	void taken_unloaded_removed() {
		Entity car = freed();
		fx.passengers(car, fx.thief("Joyrider"));
		fx.sweep();
		fx.passengers(car);
		fx.carValid.get(car).set(false);
		fx.sweep();
		assertFalse(standing(car));
	}

	// -- a removal that could not happen --------------------------------------------------

	@ParameterizedTest
	@ValueSource(strings = {"tick", "sweep"})
	@DisplayName("refused_playerInside_keptTracked (c): the chase ends while a player sits in the car, before any sweep saw him: he keeps it, and it goes 120 s after he left it")
	void refused_playerInside_keptTracked(String how) {
		Entity car = waiting();
		fx.passengers(car, fx.thief("Joyrider"));
		fx.currentGroup.set(null);
		if (how.equals("tick")) {
			fx.tick();
		}
		fx.sweep();
		assertTrue(standing(car));
		fx.passengers(car);
		fx.advance(FREE_MS - 1);
		fx.sweep();
		assertTrue(standing(car), "he gets the same 120 s as any thief");
		fx.advance(1);
		fx.sweep();
		assertFalse(standing(car));
	}

	@ParameterizedTest
	@ValueSource(strings = {"abandoned", "home", "copGone", "carUnloaded", "chaseOver", "expired"})
	@DisplayName("failed_triedAgain: whatever ended the car's use, a removal that failed is tried again by every sweep until the car is gone")
	void failed_triedAgain(String how) {
		Entity car = how.equals("chaseOver") || how.equals("expired") ? freed() : fx.convert();
		fx.removeFails.set(true);
		switch (how) {
			case "abandoned", "chaseOver" -> fx.currentGroup.set(null);
			case "home" -> fx.setState(fx.rider(), CopState.RETURNING);
			case "copGone" -> fx.invalidate(fx.rider());
			case "carUnloaded" -> fx.carValid.get(car).set(false);
			case "expired" -> fx.advance(FREE_MS);
			default -> throw new IllegalArgumentException(how);
		}
		fx.sweep();
		fx.sweepTask().run();
		assertTrue(standing(car));
		fx.removeFails.set(false);
		fx.sweepTask().run();
		assertFalse(standing(car));
		verify(fx.cars, times(3)).remove(car);
		fx.sweepTask().run();
		verify(fx.cars, times(3)).remove(car);
	}

	@Test
	@DisplayName("failed_seat_triedAgain: a new car whose cop did not end up seated and that could not be removed at once goes with the next sweep")
	void failed_seat_triedAgain() {
		fx.seatWorks.set(false);
		fx.removeFails.set(true);
		Entity car = fx.convert();
		assertTrue(standing(car));
		fx.removeFails.set(false);
		fx.sweep();
		assertFalse(standing(car));
	}

	@Test
	@DisplayName("reload_playerInside_keptTracked: a reload takes every car but the one a player sits in; that one goes 120 s after he left it")
	void reload_playerInside_keptTracked() {
		Entity taken = freed();
		fx.passengers(taken, fx.thief("Joyrider"));
		fx.sweep();
		fx.units.endAll();
		assertTrue(standing(taken));
		fx.passengers(taken);
		fx.advance(FREE_MS);
		fx.sweep();
		assertFalse(standing(taken));
	}

	@Test
	@DisplayName("reload_takenAndEmpty_removed: a reload does not wait for the clock of a taken car nobody sits in")
	void reload_takenAndEmpty_removed() {
		Entity taken = freed();
		fx.passengers(taken, fx.thief("Joyrider"));
		fx.sweep();
		fx.passengers(taken);
		fx.units.endAll();
		assertFalse(standing(taken));
	}

	// -- the chase is over -----------------------------------------------------------------

	@ParameterizedTest
	@ValueSource(strings = {"groupNull", "groupChanged", "offline", "wantedCleared"})
	@DisplayName("deadCopsCar_chaseOver_goesAtOnce (d): however the chase ended, the dead cop's car goes with the next sweep, not Free_Car_Seconds later")
	void deadCopsCar_chaseOver_goesAtOnce(String how) {
		Entity car = freed();
		fx.sweep();
		assertTrue(standing(car), "the chase is on: it can still be stolen");
		endChase(how);
		fx.sweep();
		assertFalse(standing(car));
		assertEquals(1, fx.log.state("abandoned").size());
	}

	@Test
	@DisplayName("wantedCleared_liveCar_goesAtOnce: his wanted level is gone but the cops still walk home in his group: their cars go at once")
	void wantedCleared_liveCar_goesAtOnce() {
		Entity car = waiting();
		fx.level.set(0);
		fx.sweep();
		assertFalse(standing(car));
	}

	@Test
	@DisplayName("search_isStillTheChase: he escaped (level 0) but the squad searches for him: the cars stay until the search is over")
	void search_isStillTheChase() {
		fx.cop(11, CopState.PURSUING);
		Entity freed  = freed();
		fx.carTo(freed, -30);
		fx.tick();
		Entity driven = fx.car();
		when(fx.copManager.isSearching(fx.targetId)).thenReturn(true);
		fx.level.set(0);
		fx.sweep();
		assertTrue(standing(freed));
		assertTrue(standing(driven));
		when(fx.copManager.isSearching(fx.targetId)).thenReturn(false);
		fx.sweep();
		assertFalse(standing(freed));
		assertFalse(standing(driven));
	}

	// -- longer tracking changes nothing else ---------------------------------------------

	@Test
	@DisplayName("taken_isNoObstacle: a taken car, empty again on the spawn spot, blocks no new police car and does not count in Max_Per_Chase")
	void taken_isNoObstacle() {
		PoliceCarSettings d = PoliceCarSettings.DEFAULT;
		fx.settings.set(new PoliceCarSettings(d.enabled(), d.minLevel(), d.carType(), 1, d.bailDistance(), d.remountRadius(),
		                                      d.freeCarSeconds()));
		fx.cop(11, CopState.PURSUING);
		Entity car = waiting();
		fx.passengers(car, fx.thief("Joyrider"));
		fx.sweep();
		fx.passengers(car);
		fx.tick();
		verify(fx.cars, times(2)).spawn(anyString(), any(Location.class), any(UUID.class));
	}
}

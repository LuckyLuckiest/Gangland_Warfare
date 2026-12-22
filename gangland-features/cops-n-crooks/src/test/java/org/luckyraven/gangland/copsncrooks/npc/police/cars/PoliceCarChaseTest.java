package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * F2 (0.24.0): a whole chase on a straight road, tick by tick, {@link PoliceCarUnits} against a car that moves as the
 * gadget module's {@code VehicleMovementTask} moves the shipped police cruiser. This module cannot see that class, so its
 * straight-road rules and the numbers of {@code items/cars.yml} are repeated here; {@code CarAddonLoadTest} pins the file.
 */
@DisplayName("Police car chase on a straight road (F2)")
class PoliceCarChaseTest {

	/** The shipped {@code police_cruiser}. */
	private static final double CRUISER = 0.9;
	/** A player's sports car at full speed, as measured on the sandbox. */
	private static final double SPORTS  = 0.85;

	/** {@code Cops.Behaviour.Alert_Range}: how far the rider's own pursuit reports him to the squad. */
	private static final double ALERT_RANGE = 40.0;
	/** {@code Cops.Spawn.Visibility_Check_Distance}: how far the cop in the car sees him. */
	private static final double OWN_SIGHT   = 48.0;
	private static final int    AI_TICKS    = 10;
	private static final int    MOVE_TICKS  = 4;

	private static final double ACCEL       = 0.04;
	private static final double BRAKE       = 0.06;
	private static final double ARRIVE      = 3.0;
	private static final double STOP_MARGIN = 1.5;

	/** One chase; {@code phase} shifts the AI tick and the car move events against each other. */
	private static final class Chase implements AutoCloseable {

		final PoliceCarFixture fx   = new PoliceCarFixture();
		final List<Double>     gaps = new ArrayList<>();
		final double           top;
		final double           ownSight;
		final int              phase;

		double suspect;
		double at;
		double speed;
		Entity car;
		long   now;
		long   seen;
		int    ticks;

		Chase(double top, double ownSight, int phase) {
			this.top      = top;
			this.ownSight = ownSight;
			this.phase    = phase;
		}

		void run(int count, double suspectSpeed) {
			for (int i = 0; i < count && fx.log.state("parked").isEmpty(); i++) {
				tick(suspectSpeed);
			}
		}

		private void tick(double suspectSpeed) {
			ticks++;
			now += 50;
			fx.clock.addAndGet(50);
			suspect += suspectSpeed;
			fx.targetPos[0] = suspect;
			if (suspectSpeed > 0 && ticks % MOVE_TICKS == phase / AI_TICKS) {
				fx.units.onCarMove(fx.target, new Location(fx.world, suspect, 64, 0));
			}
			if (car != null) {
				drive();
				gaps.add(suspect - at);
			}
			if (ticks % AI_TICKS == phase % AI_TICKS) {
				think();
			}
		}

		/** The rider's own pursuit runs first and reports to the squad, then the police cars tick. */
		private void think() {
			if (car == null || suspect - at <= ALERT_RANGE) {
				seen = now;
			}
			fx.sightedAgo.set(now - seen);
			fx.fresh.set(now - seen <= 1500);
			fx.ownSight.set(car != null && suspect - at <= ownSight);
			fx.tick();
			if (car == null && !fx.carsMade.isEmpty()) {
				car = fx.car();
				at  = car.getLocation().getX();
			}
		}

		private void drive() {
			List<Location> path = new ArrayList<>();
			if (!fx.steers.isEmpty() && fx.lastSteer().forward()) {
				for (Location point : fx.lastSteer().path()) {
					if (!path.isEmpty() || point.getX() - at > ARRIVE) {
						path.add(point);
					}
				}
			}
			double next = Math.min(top, speed + ACCEL);
			boolean room = !path.isEmpty()
			               && path.get(path.size() - 1).getX() - at - next - stopDistance(next) >= STOP_MARGIN;
			speed = room ? next : Math.max(0, speed - BRAKE);
			at += speed;
			fx.carTo(car, at);
		}

		private static double stopDistance(double speed) {
			double distance = 0;
			for (double v = speed - BRAKE; v > 0; v -= BRAKE) {
				distance += v;
			}
			return distance;
		}

		/** The longest run of ticks the car stayed within {@code blocks} of him. */
		int longestWithin(double blocks) {
			int best = 0;
			int run  = 0;
			for (double gap : gaps) {
				run  = gap <= blocks ? run + 1 : 0;
				best = Math.max(best, run);
			}
			return best;
		}

		@Override
		public void close() {
			fx.close();
		}
	}

	@ParameterizedTest
	@ValueSource(doubles = {0.8, SPORTS})
	@DisplayName("cruiser_keepsUp: 30 s after it is sent the police cruiser has been within 40 blocks of a sports car at full speed for 20 s on end, whatever the tick phase")
	void cruiser_keepsUp(double suspectSpeed) {
		for (int phase = 0; phase < AI_TICKS * MOVE_TICKS; phase++) {
			try (Chase chase = new Chase(CRUISER, OWN_SIGHT, phase)) {
				chase.run(100 + 600, suspectSpeed);
				assertTrue(chase.fx.log.state("parked").isEmpty(), "still driving, phase " + phase);
				assertTrue(chase.longestWithin(40.0) >= 400, "phase " + phase + ": " + chase.longestWithin(40.0));
			}
		}
	}

	@Test
	@DisplayName("alertRangeAloneLosesHim: the car starts 32 blocks back from a standstill, so the gap passes Alert_Range before it is at speed; with a sight of 40 blocks most tick phases lose him there")
	void alertRangeAloneLosesHim() {
		int lost = 0;
		for (int phase = 0; phase < AI_TICKS * MOVE_TICKS; phase++) {
			try (Chase chase = new Chase(CRUISER, ALERT_RANGE, phase)) {
				chase.run(100 + 600, SPORTS);
				lost += chase.fx.log.state("parked").size();
			}
		}
		assertTrue(lost > AI_TICKS * MOVE_TICKS / 2, "lost in " + lost + " of 40 phases");
	}

	@ParameterizedTest
	@CsvSource({"0.8, 0.75", "0.9, 0.85"})
	@DisplayName("earlyBrake_holdsAtCruiserSpeed: when the suspect stops dead the car comes to rest 1.5 to 14 blocks short of him before the cop gets out, at every tick phase and from every gap, at 0.9 as at 0.8: the shipped Bail_Distance 10 needs no change")
	void earlyBrake_holdsAtCruiserSpeed(double top, double suspectSpeed) {
		double nearest = Double.MAX_VALUE;
		double widest  = 0;
		double fastest = 0;
		for (int phase = 0; phase < AI_TICKS * MOVE_TICKS; phase++) {
			for (int driven = 160; driven <= 1360; driven += 150) {
				try (Chase chase = new Chase(top, OWN_SIGHT, phase)) {
					chase.run(driven, suspectSpeed);
					chase.run(400, 0);
					assertEquals(1, chase.fx.log.state("parked").size(), "phase " + phase + " driven " + driven);
					double gap = chase.suspect - chase.at;
					nearest = Math.min(nearest, gap);
					widest  = Math.max(widest, gap);
					fastest = Math.max(fastest, chase.speed);
				}
			}
		}
		assertTrue(nearest >= STOP_MARGIN - 1e-6, "nearest " + nearest);
		assertTrue(widest <= 14.0, "widest " + widest);
		assertEquals(0.0, fastest, "the car stands before the cop gets out");
	}
}

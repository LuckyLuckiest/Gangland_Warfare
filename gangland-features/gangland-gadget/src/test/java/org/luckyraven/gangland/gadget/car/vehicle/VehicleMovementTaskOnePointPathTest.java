package org.luckyraven.gangland.gadget.car.vehicle;

import org.bukkit.Location;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T-1172 (round 14 NEW-2): a police car whose suspect stopped past a sharp corner (the early-brake trim leaves the car
 * one path point round the bend) took the rest of the bend with the cap off, because a one-point path was never a bend:
 * {@code cornerDistance} answered NaN for fewer than two points and {@code governingCornerSpeed} switched the cap off for a
 * short path that was not latched. The car-to-point leg can bear 80 degrees or more off the heading. The fix measures the
 * car-to-point leg of a one-point path; an empty path keeps the shipped stop.
 *
 * <p>Same harness as {@code VehicleMovementTaskCornerTest} ({@link NpcCarCornerHarness}): a straight of 40 blocks along
 * +Z, a 135 degree corner at the vertex (0, 40), the suspect stopped 14 blocks past it (trail end (9.9, 30.1)).
 */
@DisplayName("VehicleMovementTask - T-1172 one-point path past a sharp corner")
class VehicleMovementTaskOnePointPathTest extends NpcCarCornerHarness {

	/**
	 * Runs until the car is capped near the vertex (z past 36), then swaps the window to the single trail point.
	 */
	private Location driveToTheVertexThenOnePoint(List<Location> trail) {
		session.setSteerPath(trail);
		for (int i = 0; i < MAX_TICKS; i++) {
			Tick tick = tick();
			if (tick.zBefore() > 36.0) {
				break;
			}
		}
		Location last = trail.get(trail.size() - 1);
		session.setSteerPath(List.of(last));
		return last;
	}

	@Test
	@DisplayName("onePointPastSharpCorner_isCapped: the one point 12+ blocks round a 135 degree corner: no tick above the corner speed + 0.02 while the heading is still turning, both hands")
	void onePointPastSharpCorner_isCapped() {
		for (int sign : new int[] {1, -1}) {
			start(4.0);
			List<Location> trail = bendPath(40, 135.0, 14);
			if (sign == -1) {
				trail = mirrored(trail);
			}

			Location point   = driveToTheVertexThenOnePoint(trail);
			boolean  reached = false;
			double   fastest = 0.0;
			int      turning = 0;
			for (int i = 0; i < 60; i++) {
				Tick tick = tick();
				double bearing = Math.toDegrees(Math.atan2(-(point.getX() - tick.xBefore()), point.getZ() - tick.zBefore()));
				double off     = Math.abs(((tick.yawAfter() - bearing) % 360.0 + 540.0) % 360.0 - 180.0);
				// the car arrives over the cap and sheds the excess first; from the first tick at the cap it must stay there
				reached |= tick.storedAfter() <= CORNER + 0.02;
				if (reached && off > 15.0) {
					turning++;
					fastest = Math.max(fastest, tick.storedAfter());
				}
			}

			assertTrue(turning > 5, "hand " + sign + ": the car was turning towards the point at the cap for a while");
			assertTrue(fastest <= CORNER + 0.02,
			           "hand " + sign + ": the rest of the bend was taken at " + fastest + ", not at the corner speed");
		}
	}

	@Test
	@DisplayName("onePointStraightAhead_notCapped: one far point straight ahead is no bend, the car runs to the stop at full speed")
	void onePointStraightAhead_notCapped() {
		List<Tick> ticks = drive(List.of(at(0, 60)));

		double top = 0.0;
		for (Tick tick : ticks) {
			top = Math.max(top, tick.storedAfter());
		}
		assertEquals(MAX, top, EPS, "a point straight ahead is not a corner");
	}

	@Test
	@DisplayName("emptyPath_unchanged: no path at all: a car at rest stays put, a moving car brakes to rest, nothing throws")
	void emptyPath_unchanged() {
		session.setSteerPath(List.of());
		tick();
		assertEquals(0.0, lastStored(), EPS, "no path: the car stays put");

		session.setSteerPath(leg(0, 0, 0, 90, 3.0));
		for (int i = 0; i < 30; i++) {
			tick();
		}
		double moving = lastStored();
		assertTrue(moving > CORNER, "the car is moving");

		session.setSteerPath(List.of());
		double previous = moving;
		for (int i = 0; i < 40; i++) {
			tick();
			assertTrue(lastStored() <= previous + EPS, "the car brakes, never speeds up, with no path");
			previous = lastStored();
		}
		assertEquals(0.0, lastStored(), EPS, "and comes to rest");
	}
}

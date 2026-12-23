package org.luckyraven.gangland.gadget.car.vehicle;

import org.bukkit.Location;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T-1171 (council C-117, round 14 NEW-1): a bend of exactly {@code Npc_Corner_Angle} (a pickup suspect holding a steer
 * key for 15 ticks turns exactly 45.0 degrees) keeps the police car at the corner cap down the whole straight after it.
 * The exit legs stay "sharp" (bearing MORE than the angle off the approach heading) while the heading creeps towards the
 * angle from inside the turn and never reaches it, so branch B of {@code governingCornerSpeed} never lets go. The fix
 * counts a turn within {@code TURN_SLACK} (1 degree) of the angle as turned, in branch B only; branch A (the bend has
 * left the steer window) stays exactly as shipped.
 *
 * <p>Same harness as {@code VehicleMovementTaskCornerTest} ({@link NpcCarCornerHarness}): the road is a straight of 40
 * blocks along +Z, a bend at the vertex (0, 40), a straight of 60 blocks, one trail point every 3 blocks.
 */
@DisplayName("VehicleMovementTask - T-1171 exact-angle corner latch")
class VehicleMovementTaskExactAngleTest extends NpcCarCornerHarness {

	/**
	 * Distance along the exit leg from the vertex (0, 40) of the point {@code (x, z)}; the exit bears {@code degrees}
	 * towards +X ({@code sign} 1) or -X ({@code sign} -1).
	 */
	private static double alongExit(double x, double z, double degrees, int sign) {
		double radians = Math.toRadians(degrees);
		return sign * x * Math.sin(radians) + (z - 40.0) * Math.cos(radians);
	}

	@Test
	@DisplayName("pickupBend45_releasedWithin20Blocks: a bend of 45.0 (and 45.01) against the 45 knob lets go: back above 0.5 b/t 20 blocks after the bend, both hands")
	void pickupBend45_releasedWithin20Blocks() {
		// 45.0 is the pickup's 15-tick key press; float noise decides per hand whether its exit legs count as sharp, so
		// 45.01 pins the same case independent of the noise
		for (double degrees : new double[] {45.0, 45.01}) {
			for (int sign : new int[] {1, -1}) {
				start(4.0);
				List<Location> trail = sign == 1 ? bendPath(40, degrees, 60) : mirrored(bendPath(40, degrees, 60));

				List<Tick> ticks = drive(trail);

				double slowest = MAX;
				double at20    = Double.NaN;
				for (Tick tick : ticks) {
					double along = alongExit(sign * tick.xBefore(), tick.zBefore(), degrees, 1);
					if (along > 0.0 && along < 12.0) {
						slowest = Math.min(slowest, tick.storedAfter());
					}
					if (Double.isNaN(at20) && along >= 20.0) {
						at20 = tick.storedAfter();
					}
				}

				String label = "bend " + degrees + " hand " + sign + ": ";
				if (degrees > 45.0) {
					assertTrue(slowest <= CORNER + BRAKE + 1e-6, label + "the car slowed for the bend first, slowest " + slowest);
				}
				assertTrue(!Double.isNaN(at20), label + "the car got 20 blocks down the exit");
				assertTrue(at20 > 0.5, label + "still capped 20 blocks after the bend, stored speed " + at20);
			}
		}
	}

	@Test
	@DisplayName("bend46_releasedWithinTheSlackNotBefore: a 46 degree bend (turn speed 2) lets go at the first tick turned 44.0 or more, never earlier, both hands")
	void bend46_releasedWithinTheSlackNotBefore() {
		for (int sign : new int[] {1, -1}) {
			start(2.0);

			List<Tick> ticks = drive(sign == 1 ? bendPath(40, 46.0, 60) : mirrored(bendPath(40, 46.0, 60)));

			boolean atCap        = false;
			boolean sawSlackBand = false;
			double  releaseYaw   = Double.NaN;
			for (Tick tick : ticks) {
				double turned = Math.abs(tick.yawAfter());
				if (tick.storedAfter() <= CORNER + EPS && tick.zBefore() > 30.0 && tick.zBefore() < 41.0) {
					atCap = true;
				}
				sawSlackBand |= atCap && turned >= 44.0 && turned < 45.0;
				if (atCap && Double.isNaN(releaseYaw) && tick.storedAfter() > CORNER + EPS) {
					releaseYaw = turned;
				}
				if (atCap && Double.isNaN(releaseYaw) && turned < 43.99) {
					assertTrue(tick.storedAfter() <= CORNER + EPS,
					           "hand " + sign + ": left the cap at yaw " + tick.yawAfter() + " z " + tick.zBefore() + " speed " + tick.storedAfter());
				}
			}

			String label = "hand " + sign + ": ";
			assertTrue(atCap, label + "the car slowed to the corner speed before the bend");
			assertTrue(sawSlackBand, label + "the heading passed through the band 44.0-45.0 while capped (the test is not vacuous)");
			assertTrue(releaseYaw >= 44.0 - 1e-4, label + "released at yaw " + releaseYaw + ", before the 44.0 slack edge");
			assertTrue(releaseYaw < 45.0, label + "released at yaw " + releaseYaw + ", not in the slack band: the exact-angle latch");
		}
	}

	@Test
	@DisplayName("branchA_releasesUnchanged: the shipped branch A release (the bend left the window, Release 2/3) happens on the same tick as before the fix")
	void branchA_releasesUnchanged() {
		start(4.0);

		// bend of 50 degrees; once the car is capped near the vertex the window is renewed with a straight run
		// along the heading that lacks the bend (branch A: no leg is sharp any more)
		session.setSteerPath(bendPath(40, 50.0, 60));
		int swapped = -1;
		for (int i = 0; i < MAX_TICKS && swapped < 0; i++) {
			Tick tick = tick();
			if (tick.zBefore() > 30.0 && tick.storedAfter() <= CORNER + EPS) {
				swapped = i;
			}
		}
		assertTrue(swapped >= 0, "the car reached the cap");
		session.setSteerPath(leg(posX, posZ, posX, posZ + 120.0, 3.0));

		int released = -1;
		for (int i = 0; i < 120 && released < 0; i++) {
			Tick tick = tick();
			if (tick.storedAfter() > CORNER + EPS) {
				released = i;
			}
		}

		assertEquals(PINNED_BRANCH_A_RELEASE_TICK, released, "branch A release tick on the shipped head (TURN_SLACK is not applied there)");
	}

	@Test
	@DisplayName("branchA_heldInSlackBand: branch A (the bend left the window) still holds the cap while the heading is in the slack band 44.0-45.0 with the corner point ahead, both hands (TURN_SLACK belongs to branch B only)")
	void branchA_heldInSlackBand() {
		for (int sign : new int[] {1, -1}) {
			// a fast turn speed (20 degrees per tick): the heading reaches the 44.5 jog bearing in three ticks, so the
			// corner point (0, 40) is still ahead and the new window still runs within 3 blocks of it
			start(20.0);
			List<Location> approach = bendPath(40, 90.0, 60);
			session.setSteerPath(sign == 1 ? approach : mirrored(approach));

			boolean capped = false;
			for (int i = 0; i < MAX_TICKS && !capped; i++) {
				Tick tick = tick();
				capped = tick.storedAfter() <= CORNER + EPS && tick.zBefore() >= 36.2 && tick.zBefore() < 38.0;
			}
			assertTrue(capped, "hand " + sign + ": the car reached the cap 2.0-3.8 blocks short of the corner point");

			// branch A: the renewed window lacks the bend (every leg within 45 of the approach heading); its first leg
			// bears 44.5 degrees off it, inside the slack band, and passes within 3 blocks of the corner point
			double radians = Math.toRadians(44.5);
			double toX     = posX + sign * Math.sin(radians) * 30.0;
			double toZ     = posZ + Math.cos(radians) * 30.0;
			session.setSteerPath(leg(posX, posZ, toX, toZ, 6.0));

			int inBand = 0;
			for (int i = 0; i < 12; i++) {
				Tick   tick   = tick();
				double turned = Math.abs(tick.yawAfter());
				if (turned >= 44.0 && turned < 45.0) {
					inBand++;
					assertTrue(tick.storedAfter() <= CORNER + EPS,
					           "hand " + sign + ": branch A let go at yaw " + tick.yawAfter() + " (inside the slack band), speed "
					           + tick.storedAfter() + ": TURN_SLACK leaked into branch A");
				}
			}
			assertTrue(inBand >= 2, "hand " + sign + ": the heading sat in the slack band for " + inBand + " ticks (the test is not vacuous)");
		}
	}

	/**
	 * Measured on the shipped head (6175517fc lineage, 0.23.1): ticks after the window swap until the car leaves the cap.
	 */
	private static final int PINNED_BRANCH_A_RELEASE_TICK = 8;
}

package org.luckyraven.gangland.gadget.car.vehicle;

import org.bukkit.Location;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T-1163 (council C-115, round 14 acceptance): a police car that follow-stopped within about 5 blocks of a vertex restarts
 * with its heading snapped to the first path point 3 or more blocks ahead (`steerToward`, the at-rest snap), already 30-45
 * degrees into the bend, and then takes the rest of the bend over the corner speed (live: 12.8 to 16 b/s against 6.0).
 *
 * <p>The replay: the suspect's real trail of round 14 row PCAR-12e try 4 (entity 7 of `view-pcar12e.jsonl`, thinned to
 * one point per 3 blocks), the police car (car 47) at rest at its live rest point (150.16, 308.33) in front of the
 * vertex (150, 310) of the corner B, restarting with PoliceCarUnits' feed: a forward cursor, the 16 points after it,
 * renewed every 10 ticks, the points within 3 blocks of the car dropped. The measure is the highest stored speed within
 * 6 blocks of the vertex while the heading is more than 15 degrees off both the entry (0) and the exit (-90).
 *
 * <p>The red line (K5): an in-bend restart speed of 0.64 b/t (12.8 b/s, the lowest live reading). NOT the corner speed
 * plus 0.2: the shipped chord family reaches 0.56. The simulator replay of 2026-12-14 (vmt_sim, same numbers): at the
 * live rest point the car reaches 0.38; one block either side reaches up to 0.66 (see the neighbourhood pin).
 */
@DisplayName("VehicleMovementTask - T-1163 live-trail restart replay")
class T1163ReplayTest extends NpcCarCornerHarness {

	private static final double[][] TRAIL = {
			{45.50, 300.50}, {48.62, 300.50}, {52.04, 300.50}, {55.32, 300.50}, {59.82, 300.50}, {63.12, 300.50},
			{66.72, 300.50}, {69.90, 300.50}, {72.92, 300.50}, {76.94, 300.50}, {80.96, 300.50}, {84.80, 300.50},
			{87.84, 300.50}, {91.14, 300.50}, {94.62, 300.50}, {98.58, 300.50}, {102.98, 300.50}, {107.72, 300.50},
			{112.44, 300.50}, {117.18, 300.50}, {121.02, 300.50}, {125.58, 300.50}, {130.38, 300.50}, {134.58, 300.50},
			{139.30, 300.50}, {143.68, 300.50}, {146.98, 300.51}, {150.16, 301.05}, {153.49, 302.67}, {150.85, 306.28},
			{149.89, 309.50}, {153.52, 310.54}, {157.34, 310.42}, {161.89, 311.82}, {166.40, 312.93}, {171.18, 312.69},
			{175.32, 311.30}, {178.81, 309.42}, {183.35, 307.93}, {187.89, 308.00}, {192.12, 309.62}, {196.14, 311.98},
			{200.63, 313.65}, {205.09, 314.11}, {209.36, 313.27}, {213.51, 310.91}, {217.44, 308.17}, {221.16, 306.66},
			{224.17, 306.18}, {227.39, 306.42}, {230.81, 307.75}
	};

	private static final double VERTEX_X = 150.0;
	private static final double VERTEX_Z = 310.0;
	private static final double LIVE_RED = 0.64;

	private static double offBy(double a, double b) {
		return Math.abs(((a - b) % 360.0 + 540.0) % 360.0 - 180.0);
	}

	/**
	 * The restart of the police car from rest at {@code (x, z)} facing +Z on the live trail: the highest stored speed in the bend.
	 */
	private double restartInBend(double x, double z) {
		startAt(x, z, 0f);

		int cursor = 0;
		double best = Double.MAX_VALUE;
		for (int k = 0; k < TRAIL.length; k++) {
			double d = Math.hypot(TRAIL[k][0] - x, TRAIL[k][1] - z);
			if (d < best) {
				best   = d;
				cursor = k;
			}
		}

		double fastest = 0.0;
		for (int i = 0; i < 160; i++) {
			if (i % 10 == 0) {
				List<Location> ahead = new ArrayList<>();
				for (int k = cursor + 1; k < TRAIL.length && ahead.size() < 16; k++) {
					ahead.add(at(TRAIL[k][0], TRAIL[k][1]));
				}
				int first = 0;
				while (first < ahead.size() && Math.hypot(ahead.get(first).getX() - posX, ahead.get(first).getZ() - posZ) < 3.0) {
					first++;
				}
				session.setSteerPath(new ArrayList<>(ahead.subList(first, ahead.size())));

				double nearest = Double.MAX_VALUE;
				int    next    = cursor;
				for (int k = cursor; k < Math.min(TRAIL.length, cursor + 17); k++) {
					double d = Math.hypot(TRAIL[k][0] - posX, TRAIL[k][1] - posZ);
					if (d < nearest) {
						nearest = d;
						next    = k;
					}
				}
				cursor = next;
			}

			Tick tick = tick();
			double yaw = tick.yawAfter();
			if (Math.hypot(tick.xBefore() - VERTEX_X, tick.zBefore() - VERTEX_Z) <= 6.0 && offBy(yaw, -90.0) > 15.0
			    && offBy(yaw, 0.0) > 15.0) {
				fastest = Math.max(fastest, tick.storedAfter());
			}
		}
		return fastest;
	}

	@Test
	@DisplayName("liveTrailR14_restartBelow064: from the live rest point (150.16, 308.33) the restart in the bend stays under 0.64 b/t (12.8 b/s)")
	void liveTrailR14_restartBelow064() {
		double fastest = restartInBend(150.16, 308.33);

		assertTrue(fastest < LIVE_RED, "restart in the bend reached " + fastest + " b/t (" + fastest * 20 + " b/s)");
	}

	@Test
	@DisplayName("liveTrailR14_neighbourhood_pin: the restart one block either side of the live rest point is recorded, on the same trail")
	void liveTrailR14_neighbourhood_pin() {
		double worst = 0.0;
		for (double x : new double[] {149.2, 149.7, 150.16, 150.7, 151.2}) {
			for (double z : new double[] {307.3, 307.8, 308.33, 308.8, 309.3}) {
				worst = Math.max(worst, restartInBend(x, z));
			}
		}

		// measured 2026-12-14 on the shipped head: 0.66 (13.2 b/s) at x 151.0-151.2, z 308.33; the at-rest-no-refresh candidate changes none; the 0.70 bound sits above the live red line of 0.64
		assertTrue(worst < 0.70, "worst restart in the bend within one block of the live rest point " + worst);
	}

	@Test
	@DisplayName("syntheticAtRest90_pin: a car at rest 2.5 blocks short of a 90 degree vertex (snapped heading about 50 degrees round) is recorded, not the decider")
	void syntheticAtRest90_pin() {
		double worst = 0.0;
		for (double z : new double[] {36.5, 37.0, 37.5, 38.0}) {
			startAt(0, z, 0f);
			List<Location> path = new ArrayList<>(bendPath(40, 90.0, 60));
			session.setSteerPath(path);
			for (int i = 0; i < 80; i++) {
				Tick tick = tick();
				double yaw = tick.yawAfter();
				if (Math.hypot(tick.xBefore(), tick.zBefore() - 40.0) <= 6.0 && offBy(yaw, -90.0) > 15.0 && offBy(yaw, 0.0) > 15.0) {
					worst = Math.max(worst, tick.storedAfter());
				}
			}
		}

		assertTrue(worst < 0.70, "synthetic at-rest restart in the bend " + worst);
	}
}

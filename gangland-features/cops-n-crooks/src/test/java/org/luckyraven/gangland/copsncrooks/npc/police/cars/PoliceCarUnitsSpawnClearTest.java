package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.23.1 acceptance round 6, T-1127 (open): a second police car spawned 8 blocks AHEAD of a driven one (16 b/s) and the
 * pair then locked 2-7 s. Two pins. SPAWN_CLEAR (24): no car is spawned on a spot that is ahead of a DRIVEN car of the
 * chase (spot time >= that car's cursor) and closer than 24 blocks to it; a spot behind it, or 24+ blocks away, or near
 * a WAITING car (FOLLOW_GAP only) is fine. Tie-break: two driven cars with EQUAL cursors, both within FOLLOW_GAP of
 * each other, no longer both skip the trim: the one nearer the trail head is "ahead", the other is cut short of it.
 * Scene (see {@link PoliceCarFixture}): spawn spot x=27 (time T0+1800), trail points every 3 blocks up to x=60, a car
 * at the spot may follow points x=30..45.
 */
@DisplayName("PoliceCarUnits spawn clear and equal-cursor tie (T-1127, round 6)")
class PoliceCarUnitsSpawnClearTest {

	private PoliceCarFixture fx;

	@BeforeEach
	void setUp() {
		fx = new PoliceCarFixture();
	}

	@AfterEach
	void tearDown() {
		fx.close();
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
	@DisplayName("spawnClear_refusesSpotAheadOfDrivenCar: a driven car 17 blocks behind the spot (cursor not past it) blocks the second spawn")
	void spawnClear_refusesSpotAheadOfDrivenCar() {
		fx.cop(11, CopState.PURSUING);
		Entity a = fx.convert();
		fx.carTo(a, 10);
		fx.tick();
		assertEquals(1, fx.carsMade.size(), "the spot (x=27) is ahead of driven car A and 17 < 24 blocks from it: no second car");
	}

	@Test
	@DisplayName("spawnClear_allowsSpotAheadBeyond24: a driven car 25 blocks behind the spot does not block it")
	void spawnClear_allowsSpotAheadBeyond24() {
		fx.cop(11, CopState.PURSUING);
		Entity a = fx.convert();
		fx.carTo(a, 2);
		fx.tick();
		assertEquals(2, fx.carsMade.size(), "25 blocks is clear");
	}

	@Test
	@DisplayName("spawnClear_allowsSpotBehindDrivenCar: a driven car ahead of the spot (12 blocks) does not block it")
	void spawnClear_allowsSpotBehindDrivenCar() {
		fx.cop(11, CopState.PURSUING);
		Entity a = fx.convert();
		fx.carTo(a, 39);
		fx.tick();
		assertEquals(2, fx.carsMade.size(), "the spot is behind A: only the 6-block gap rule applies");
	}

	@Test
	@DisplayName("equalCursor_cutsTheCarFartherFromTheTrailHead: tied cursors, 4 blocks apart: the rear car is trimmed, the front car is not")
	void equalCursor_cutsTheCarFartherFromTheTrailHead() {
		fx.cop(11, CopState.PURSUING);
		Entity a = fx.convert();
		fx.carTo(a, 2);
		fx.tick();
		assertEquals(2, fx.carsMade.size(), "scene: B spawned at the same spot, same cursor as A");
		Entity b = fx.car();
		fx.carTo(a, 24);
		fx.carTo(b, 28);
		fx.steers.clear();
		fx.tick();
		PoliceCarFixture.Steer rear = lastSteerOf(a);
		PoliceCarFixture.Steer front = lastSteerOf(b);
		assertTrue(rear.path().isEmpty() || lastX(rear.path()) <= 28 - 6.0 + 1e-9,
		           "the rear car's path is cut 6 blocks short of the front car");
		assertFalse(front.path().isEmpty(), "the front car keeps its path");
		assertEquals(45.0, lastX(front.path()), 1e-9, "the front car follows the trail to the end of its window");
	}
}

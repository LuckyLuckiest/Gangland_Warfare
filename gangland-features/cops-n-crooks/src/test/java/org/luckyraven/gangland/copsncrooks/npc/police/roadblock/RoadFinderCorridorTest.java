package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadFinder.PathPoint;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("RoadFinder.corridor - follows the road from the car")
class RoadFinderCorridorTest {

	private static final List<String> ROAD = List.of("GRAY_CONCRETE");

	@Test
	@DisplayName("a straight road: one point per block, heading kept, on the road centre line")
	void straight() {
		List<PathPoint> points = RoadFinder.corridor(RoadTerrain.straight("GRAY_CONCRETE"), 100.5, 65.0, 0.5, 1, 0, 60, ROAD);

		assertEquals(60, points.size());
		assertEquals(101.5, points.get(0).x(), 1e-9);
		assertEquals(160.5, points.get(59).x(), 1e-9);
		assertEquals(0.5, points.get(59).z(), 1e-9);
		assertEquals(64, points.get(59).floorY());
	}

	@Test
	@DisplayName("a 90 degree bend at x 133: the points leave the straight line and end up on the arm along +z")
	void bend() {
		RoadTerrain terrain = new RoadTerrain().fill(0, 133, 64, -3, 3, "GRAY_CONCRETE").fill(127, 133, 64, -3, 400, "GRAY_CONCRETE");

		List<PathPoint> points = RoadFinder.corridor(terrain, 100.5, 65.0, 0.5, 1, 0, 60, ROAD);

		PathPoint last = points.get(points.size() - 1);
		assertTrue(last.x() >= 127 && last.x() < 134, "on the arm: " + last);
		assertTrue(last.z() > 12, "round the corner: " + last);
	}

	@Test
	@DisplayName("a gap in the road: the walk goes straight on over it and the points still come back")
	void gapStraightProjection() {
		RoadTerrain terrain = new RoadTerrain().fill(0, 110, 64, -3, 3, "GRAY_CONCRETE").fill(120, 400, 64, -3, 3, "GRAY_CONCRETE");

		List<PathPoint> points = RoadFinder.corridor(terrain, 100.5, 65.0, 0.5, 1, 0, 60, ROAD);

		assertEquals(60, points.size());
		PathPoint last = points.get(59);
		assertTrue(last.x() > 155 && Math.abs(last.z()) < 3, "back on the road ahead: " + last);
		assertEquals(64, last.floorY());
	}

	@Test
	@DisplayName("a zero heading has no corridor")
	void zeroHeading() {
		assertTrue(RoadFinder.corridor(RoadTerrain.straight("GRAY_CONCRETE"), 100.5, 65.0, 0.5, 0, 0, 60, ROAD).isEmpty());
	}
}

package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadFinder.Cell;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.22.0 lane roadblocks, P-ROAD-1: where the line goes. The car drives at y 65 over a road whose surface block is at
 * y 64 (so the barrier cells are at y 65 = surface + 1), heading +x unless a test says otherwise.
 */
@DisplayName("RoadFinder - the line across the road ahead")
class RoadFinderTest {

	private static final List<String> ROADS = List.of("BLACK_CONCRETE", "GRAY_CONCRETE", "STONE");

	private static List<Cell> line(RoadTerrain terrain, List<String> roads) {
		// from (99.5, 0.5) to (100.5, 65, 0.5): heading +x, 40 blocks ahead is column x 140
		return sorted(RoadFinder.line(terrain, 99.5, 0.5, 100.5, 65.0, 0.5, 40, 5, roads));
	}

	/** The order of the cells is the finder's own business: tests compare them by x, then y, then z. */
	private static List<Cell> sorted(List<Cell> cells) {
		return cells.stream().sorted(java.util.Comparator.comparingInt(Cell::x).thenComparingInt(Cell::y)
		                                                   .thenComparingInt(Cell::z)).toList();
	}

	private static List<Cell> column(int x, int y, int zFrom, int zTo) {
		return java.util.stream.IntStream.rangeClosed(zFrom, zTo).mapToObj(z -> new Cell(x, y, z)).toList();
	}

	@Test
	@DisplayName("heading +x, a 7-wide GRAY_CONCRETE road: 5 cells at x+40 spanning z-2..z+2 at surface+1")
	void straightRoad_lineAcrossHeading() {
		assertEquals(column(140, 65, -2, 2), line(RoadTerrain.straight("GRAY_CONCRETE"), ROADS));
	}

	@Test
	@DisplayName("heading +z: the line runs across x, 40 blocks ahead in z")
	void straightRoad_zHeading() {
		RoadTerrain terrain = new RoadTerrain().fill(-3, 3, 64, 0, 400, "STONE");

		List<Cell> cells = sorted(RoadFinder.line(terrain, 0.5, 99.5, 0.5, 65.0, 100.5, 40, 5, ROADS));

		assertEquals(java.util.stream.IntStream.rangeClosed(-2, 2).mapToObj(x -> new Cell(x, 65, 140)).toList(), cells);
	}

	@Test
	@DisplayName("grass ahead with a road list set: nothing; with the grass in the list the same layout gets its line")
	void noRoadMaterial_none() {
		RoadTerrain grass = RoadTerrain.straight("GRASS_BLOCK");

		assertEquals(List.of(), line(grass, ROADS));
		assertEquals(5, line(grass, List.of("GRASS_BLOCK")).size());
	}

	@Test
	@DisplayName("an empty road list accepts any solid surface")
	void emptyListAnySolid() {
		assertEquals(column(140, 65, -2, 2), line(RoadTerrain.straight("GRASS_BLOCK"), List.of()));
	}

	@Test
	@DisplayName("a cell with a lamp post (not air) above the surface is skipped, the rest stay")
	void onlyAirCellsUsed() {
		RoadTerrain terrain = RoadTerrain.straight("GRAY_CONCRETE").set(140, 65, 1, "OAK_FENCE");

		List<Cell> cells = line(terrain, ROADS);

		assertEquals(List.of(new Cell(140, 65, -2), new Cell(140, 65, -1), new Cell(140, 65, 0), new Cell(140, 65, 2)),
		             cells);
	}

	@Test
	@DisplayName("a road narrower than the width gets only its own cells (never a fence on the verge)")
	void narrowRoad_onlyRoadCells() {
		RoadTerrain terrain = new RoadTerrain().fill(0, 400, 64, -1, 1, "GRAY_CONCRETE");

		assertEquals(column(140, 65, -1, 1), line(terrain, ROADS));
	}

	@Test
	@DisplayName("the road ends before the spot (a bend): nothing; extended to the spot it gets its line")
	void roadEndsBeforeSpot_none() {
		RoadTerrain bend = new RoadTerrain().fill(0, 120, 64, -3, 3, "GRAY_CONCRETE");
		RoadTerrain full = new RoadTerrain().fill(0, 145, 64, -3, 3, "GRAY_CONCRETE");

		assertEquals(List.of(), line(bend, ROADS));
		assertEquals(5, line(full, ROADS).size());
	}

	@Test
	@DisplayName("the surface is found a step above or below the car: a hill at the spot moves the line up")
	void slopeMovesTheLine() {
		RoadTerrain terrain = RoadTerrain.straight("GRAY_CONCRETE").fill(135, 145, 66, -3, 3, "GRAY_CONCRETE");

		assertEquals(column(140, 67, -2, 2), line(terrain, ROADS));
	}

	@Test
	@DisplayName("no movement (from == to) has no heading: nothing")
	void zeroHeading_none() {
		RoadTerrain road = RoadTerrain.straight("GRAY_CONCRETE");

		assertEquals(List.of(), RoadFinder.line(road, 100.5, 0.5, 100.5, 65.0, 0.5, 40, 5, ROADS));
		assertTrue(line(road, ROADS).size() > 0, "control: a moving car gets a line");
	}

	@Test
	@DisplayName("a width of 0 lays nothing")
	void zeroWidth_none() {
		RoadTerrain road = RoadTerrain.straight("GRAY_CONCRETE");

		assertEquals(List.of(), RoadFinder.line(road, 99.5, 0.5, 100.5, 65.0, 0.5, 40, 0, ROADS));
		assertEquals(5, RoadFinder.line(road, 99.5, 0.5, 100.5, 65.0, 0.5, 40, 5, ROADS).size());
	}

	@Test
	@DisplayName("the cells come in line order, end to end (staff spots are picked by index: ends first, then inward): 5 cells, neighbours differ by exactly one block")
	void lineContiguousAcross() {
		List<Cell> cells = RoadFinder.line(RoadTerrain.straight("GRAY_CONCRETE"), 99.5, 0.5, 100.5, 65.0, 0.5, 40, 5,
		                                   List.of());

		assertEquals(5, cells.size());
		for (int i = 1; i < cells.size(); i++) {
			Cell a = cells.get(i - 1);
			Cell b = cells.get(i);
			assertEquals(1, Math.abs(a.x() - b.x()) + Math.abs(a.z() - b.z()), "cells " + (i - 1) + " and " + i);
		}
	}
}

package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockService.Decision;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 pre-gate, T-1030 / council C-69: the roadblock is searched AHEAD along the route (Distance_Ahead, then every
 * Search_Step up to Max_Distance_Ahead), never at a watched spot, and lives until the driver has had time to arrive.
 * The fixture driver is at x 100.5 heading +x at 8 b/s on a 7-wide road (z -3..3, surface y 64).
 */
@DisplayName("RoadblockService - route search ahead (C-69)")
class RoadblockRouteSearchTest {

	private RoadblockFixture fx;
	private Player           suspect;

	@BeforeEach
	void setUp() {
		fx      = new RoadblockFixture();
		suspect = fx.suspect();
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	@SuppressWarnings("unchecked")
	private Map<Location, BlockData> placed(String owner, long millis) {
		ArgumentCaptor<Map<Location, BlockData>> captor = ArgumentCaptor.forClass(Map.class);
		verify(fx.tempBlocks).place(eq(owner), captor.capture(), eq(millis));
		return captor.getValue();
	}

	private static List<String> cells(Map<Location, BlockData> changes) {
		List<String> cells = new ArrayList<>();
		changes.keySet().forEach(location -> cells.add(RoadblockFixture.cell(location)));
		return cells;
	}

	private void watchedUpTo(int maxBlockX) {
		when(fx.spawner.watched(argThat((Location l) -> l != null && l.getBlockX() <= maxBlockX))).thenReturn(true);
	}

	/** The shipped settings with the barrier's distance, search range and step replaced. */
	private static RoadblockSettings withDistances(int ahead, int max, int step) {
		RoadblockSettings s = RoadblockFixture.SHIPPED;
		return new RoadblockSettings(s.enabled(), s.minStars(), s.minSpeed(), ahead, max, step, s.width(),
		                             s.barrierMaterial(), s.restoreSeconds(), s.staffCops(), s.cooldownSeconds(),
		                             s.roadMaterials(), s.spike());
	}

	@Test
	@DisplayName("a straight road the driver can see 50 blocks down: the barrier is laid beyond the watched stretch, first unwatched step (x 156), not given up on")
	void straightRoad_laidBeyondTheWatchedStretch() {
		watchedUpTo(150);

		assertEquals(Decision.BARRIER, fx.drive(suspect));

		assertEquals(java.util.Set.copyOf(RoadblockFixture.column(156, -2, 2)),
		             java.util.Set.copyOf(cells(placed("roadblock", 67_000L))), "40 + 2 steps of 8 = 56 blocks, 7 s at 8 b/s");
		assertFalse(cells(placed("roadblock", 67_000L)).isEmpty());
	}

	@Test
	@DisplayName("nothing is ever placed at a watched spot: every candidate up to Max_Distance_Ahead (160) watched -> NONE, no cooldown; unwatched, the same move lays it")
	void everyCandidateWatched_noneAndNoCooldown() {
		watchedUpTo(262);

		assertEquals(Decision.NONE, fx.drive(suspect));
		verify(fx.tempBlocks, never()).place(anyString(), anyMap(), anyLong());

		when(fx.spawner.watched(any())).thenReturn(false);
		assertEquals(Decision.BARRIER, fx.drive(suspect), "the skipped move burned no cooldown");
	}

	@Test
	@DisplayName("the search stops at Max_Distance_Ahead: only a spot 168 blocks out is unwatched -> nothing placed")
	void beyondMaxDistance_notTried() {
		watchedUpTo(266);

		assertEquals(Decision.NONE, fx.drive(suspect));
		verify(fx.tempBlocks, never()).place(anyString(), anyMap(), anyLong());
	}

	@Test
	@DisplayName("a candidate with no road is skipped, the search goes on: road only from x 150 on, barrier at the first road step (x 156)")
	void noRoadCandidate_skipped() {
		fx.terrain = new RoadTerrain().fill(150, 400, 64, -3, 3, "GRAY_CONCRETE");

		assertEquals(Decision.BARRIER, fx.drive(suspect));

		assertTrue(cells(placed("roadblock", 67_000L)).containsAll(RoadblockFixture.column(156, -2, 2)));
	}

	@Test
	@DisplayName("a bend: the road turns 90 degrees at x 133, the straight projection (x 140) is grass, the barrier follows the road round the corner (z 3..12, x 127..133)")
	@SuppressWarnings("unchecked")
	void bend_corridorFollowed() {
		fx.terrain = new RoadTerrain().fill(0, 133, 64, -3, 3, "GRAY_CONCRETE").fill(127, 133, 64, -3, 400, "GRAY_CONCRETE");

		assertEquals(Decision.BARRIER, fx.drive(suspect));

		ArgumentCaptor<Map<Location, BlockData>> captor = ArgumentCaptor.forClass(Map.class);
		verify(fx.tempBlocks).place(eq("roadblock"), captor.capture(), anyLong());
		assertFalse(captor.getValue().isEmpty());
		for (Location cell : captor.getValue().keySet()) {
			assertTrue(cell.getBlockX() >= 127 && cell.getBlockX() <= 133, "on the road: " + RoadblockFixture.cell(cell));
			assertTrue(cell.getBlockZ() >= 3 && cell.getBlockZ() <= 12, "round the corner: " + RoadblockFixture.cell(cell));
		}
	}

	@Test
	@DisplayName("the corridor is lost (a gap in the road, x 111..119): the search falls back to the straight projection of the heading and finds the road again at x 140")
	void corridorLost_straightProjection() {
		fx.terrain = new RoadTerrain().fill(0, 110, 64, -3, 3, "GRAY_CONCRETE").fill(120, 400, 64, -3, 3, "GRAY_CONCRETE");

		assertEquals(Decision.BARRIER, fx.drive(suspect));

		assertEquals(java.util.Set.copyOf(RoadblockFixture.column(140, -2, 2)),
		             java.util.Set.copyOf(cells(placed("roadblock", 65_000L))));
	}

	@Test
	@DisplayName("the set lives Restore_Seconds plus the travel time: 16 b/s -> 60 s + 2.5 s; 6.1 b/s -> 60 s + 6.557 s")
	void restoreIncludesTravelTime() {
		assertEquals(Decision.BARRIER, fx.service.decide(suspect, fx.at(99.5, 0.5), fx.at(100.5, 0.5), 16.0));
		placed("roadblock", 62_500L);

		fx.advance(46_000L);
		assertEquals(Decision.BARRIER, fx.service.decide(suspect, fx.at(99.5, 0.5), fx.at(100.5, 0.5), 6.1));
		placed("roadblock", 66_557L);
	}

	@Test
	@DisplayName("the travel time is capped at 30 s: 200 blocks at 6.1 b/s is 90 s, not 92.8 s")
	void travelTimeCapped() {
		fx.settings = withDistances(200, 200, 8);

		assertEquals(Decision.BARRIER, fx.service.decide(suspect, fx.at(99.5, 0.5), fx.at(100.5, 0.5), 6.1));

		placed("roadblock", 90_000L);
	}

	@Test
	@DisplayName("the staff posted for a barrier go home when the (extended) restore time comes, not a minute after placing")
	void staffDespawnAtExtendedRestore() {
		fx.drive(suspect);

		assertEquals(fx.sets.get(0).restoreAtMillis(), fx.service.posted().get(0).despawnAt());
		assertEquals(65_000L, fx.service.posted().get(0).despawnAt() - fx.patrol.clock[0]);
	}
}

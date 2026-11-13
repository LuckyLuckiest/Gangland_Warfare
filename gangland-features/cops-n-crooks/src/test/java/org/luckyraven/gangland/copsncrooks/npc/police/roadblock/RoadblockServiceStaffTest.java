package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockService.Decision;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.keystone.npc.NpcPost;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 lane roadblocks, P-ROAD-2: the barrier's staff. Cops are spawned one block behind the line ends (ends first,
 * then inward: z -2, 2, -1, 1, 0 at x 141), only where nobody watches, hold the existing POSTED state at their spot and
 * are registered per barrier as a {@link RoadblockService.Posted} that lives until the barrier's restore time.
 */
@DisplayName("RoadblockService - barrier staff")
class RoadblockServiceStaffTest {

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

	private List<String> spawnCells() {
		List<String> cells = new ArrayList<>();
		fx.spawnedAt.forEach(spot -> cells.add(RoadblockFixture.cell(spot)));
		return cells;
	}

	private void staffCops(int count) {
		RoadblockSettings s = RoadblockFixture.SHIPPED;
		fx.settings = new RoadblockSettings(s.enabled(), s.minStars(), s.minSpeed(), s.distanceAhead(), s.maxDistanceAhead(), s.searchStep(), s.width(),
		                                    s.barrierMaterial(), s.restoreSeconds(), count, s.cooldownSeconds(),
		                                    s.roadMaterials(), s.spike());
	}

	@Test
	@DisplayName("three stars: two cops spawn, tier from the level, no validate, one block behind the two line ends")
	void threeStars_staffSpawnedBehindTheLineEnds() {
		assertEquals(Decision.BARRIER, fx.drive(suspect));

		verify(fx.spawner, times(2)).spawnAtLocation(any(), eq(3), eq(false));
		assertEquals(Set.of("141,65,-2", "141,65,2"), Set.copyOf(spawnCells()));
		assertEquals(2, spawnCells().size(), "no spot used twice");
	}

	@Test
	@DisplayName("driving -x: the barrier is at x 259 and the staff stand on the far side, x 258, behind the two line ends")
	void minusXHeading_staffBehindTheLine() {
		assertEquals(Decision.BARRIER, fx.service.decide(suspect, fx.at(300.5, 0.5), fx.at(299.5, 0.5), 8.0));

		assertEquals(Set.of("258,65,-2", "258,65,2"), Set.copyOf(spawnCells()));
		assertEquals(2, spawnCells().size());
		verify(fx.tempBlocks).place(eq("roadblock"), argThat(changes -> changes.size() == 5
				&& changes.keySet().stream().allMatch(l -> l.getBlockX() == 259)), eq(65_000L));
	}

	@Test
	@DisplayName("every staff cop leaves its state for POSTED and holds a post at its own spot, watching the barrier centre")
	void staffHoldsThePost() {
		fx.drive(suspect);

		assertEquals(2, fx.spawned.size());
		for (int i = 0; i < fx.spawned.size(); i++) {
			CopNpc                    cop  = fx.spawned.get(i);
			ArgumentCaptor<NpcPost>   post = ArgumentCaptor.forClass(NpcPost.class);
			verify(cop).transitionTo(CopState.POSTED);
			verify(cop).holdPost(post.capture());
			assertEquals(RoadblockFixture.cell(fx.spawnedAt.get(i)), RoadblockFixture.cell(post.getValue().anchor()));
			assertEquals("140,65,0", RoadblockFixture.cell(post.getValue().watch()));
			assertTrue(post.getValue().leashRadius() > 0, "a post with no leash cannot hold");
		}
	}

	@Test
	@DisplayName("the staff are registered as one Posted for this suspect, due when the barrier restores")
	void postedSetDueAtRestoreTime() {
		fx.drive(suspect);

		assertEquals(1, fx.service.posted().size());
		RoadblockService.Posted posted = fx.service.posted().get(0);
		assertEquals(suspect.getUniqueId(), posted.suspect());
		assertEquals(fx.spawned, posted.cops());
		assertEquals(fx.sets.get(0).restoreAtMillis(), posted.despawnAt());
	}

	@Test
	@DisplayName("Staff_Cops is the cap: 1 cop at the first end, 3 cops ends first then inward, 0 cops a bare barrier")
	void staffCopsKey_isTheCap() {
		staffCops(1);
		fx.drive(suspect);
		assertEquals(1, spawnCells().size());
		assertTrue(Set.of("141,65,-2", "141,65,2").contains(spawnCells().get(0)), "an end first: " + spawnCells());

		fx.advance(100_000L);
		fx.spawned.clear();
		fx.spawnedAt.clear();
		staffCops(3);
		fx.drive(suspect);
		Set<String> three = Set.copyOf(spawnCells());
		assertEquals(3, spawnCells().size());
		assertTrue(three.containsAll(Set.of("141,65,-2", "141,65,2")), "both ends first: " + three);
		assertTrue(three.contains("141,65,-1") != three.contains("141,65,1"), "then exactly one inward: " + three);

		fx.advance(100_000L);
		fx.spawnedAt.clear();
		staffCops(0);
		assertEquals(Decision.BARRIER, fx.drive(suspect));
		assertEquals(List.of(), spawnCells());
	}

	@Test
	@DisplayName("a watched staff spot spawns no cop there; the unwatched one does and the barrier stays")
	void watchedStaffSpot_skipped() {
		when(fx.spawner.watched(argThat((Location spot) -> spot != null && spot.getBlockX() == 141
		                                                  && spot.getBlockZ() == 2))).thenReturn(true);

		assertEquals(Decision.BARRIER, fx.drive(suspect));

		assertEquals(List.of("141,65,-2"), spawnCells());
		assertEquals(1, fx.service.posted().get(0).cops().size());
	}

	@Test
	@DisplayName("T-920: spawnAtLocation answering null (no Citizens, a broken Cops.Tiers) still lays the barrier, nobody posted")
	void spawnReturnsNull_barrierStillPlaced() {
		fx.spawnFails = true;

		assertEquals(Decision.BARRIER, fx.drive(suspect));

		verify(fx.tempBlocks).place(any(), any(), anyLong());
		assertEquals(0, fx.service.posted().size());
	}

	@Test
	@DisplayName("staff are ungrouped: no cop is ever put in a CopGroup")
	void staffNeverGrouped() {
		fx.drive(suspect);

		assertEquals(2, fx.spawned.size());
		for (CopNpc cop : fx.spawned) {
			verify(cop, never()).setGroup(any());
		}
	}

	@Test
	@DisplayName("the spawn manager is only asked tier, watched and spawnAtLocation, never validate=true")
	void spawnerSeam() {
		fx.drive(suspect);

		verify(fx.spawner, never()).spawnAtLocation(any(), anyInt(), eq(true));
		verify(fx.spawner, times(2)).spawnAtLocation(any(), anyInt(), anyBoolean());
	}

	@Test
	@DisplayName("a second barrier after the cooldown gets its own Posted with its own restore time; the first stays")
	void secondBarrier_ownPostedSet() {
		fx.drive(suspect);
		fx.advance(46_000L);

		fx.drive(suspect);

		List<RoadblockService.Posted> posted = fx.service.posted();
		assertEquals(2, posted.size());
		assertEquals(fx.sets.get(0).restoreAtMillis(), posted.get(0).despawnAt());
		assertEquals(fx.sets.get(1).restoreAtMillis(), posted.get(1).despawnAt());
		assertEquals(4, fx.spawned.size());
		assertSame(fx.spawned.get(2), posted.get(1).cops().get(0));
	}
}

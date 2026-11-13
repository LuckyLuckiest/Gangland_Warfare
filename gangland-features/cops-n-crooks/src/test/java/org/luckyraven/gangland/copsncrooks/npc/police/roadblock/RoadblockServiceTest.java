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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 lane roadblocks, P-ROAD-1 / P-ROAD-3 / P-ROAD-4: {@link RoadblockService#decide} - the gates (enabled, stars,
 * speed, cooldown, road, view), the barrier and the spike strip going down through {@code TempBlocks}. Staff is
 * RoadblockServiceStaffTest, the lifecycle RoadblockServiceLifecycleTest.
 */
@DisplayName("RoadblockService - deciding and placing")
class RoadblockServiceTest {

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
	private Map<Location, BlockData> placedChanges(String owner, long millis) {
		ArgumentCaptor<Map<Location, BlockData>> captor = ArgumentCaptor.forClass(Map.class);
		verify(fx.tempBlocks).place(eq(owner), captor.capture(), eq(millis));
		return captor.getValue();
	}

	private static List<String> cells(Map<Location, BlockData> changes) {
		List<String> cells = new ArrayList<>();
		changes.keySet().forEach(location -> cells.add(RoadblockFixture.cell(location)));
		return cells;
	}

	@Test
	@DisplayName("three stars at 8 b/s: a barrier of 5 SPRUCE_FENCE in column x 140, 60 s + 5 s travel (40 blocks / 8 b/s), owner roadblock")
	void threeStars_barrierPlaced() {
		assertEquals(Decision.BARRIER, fx.drive(suspect));

		Map<Location, BlockData> changes = placedChanges("roadblock", 65_000L);
		assertEquals(java.util.Set.copyOf(RoadblockFixture.column(140, -2, 2)), java.util.Set.copyOf(cells(changes)));
		for (BlockData blockData : changes.values()) {
			assertSame(fx.data.get("SPRUCE_FENCE"), blockData);
		}
	}

	@Test
	@DisplayName("two stars: nothing placed; at three stars the same move gets its barrier (the skip burned no cooldown)")
	void belowStars_none() {
		fx.stars = 2;

		assertEquals(Decision.NONE, fx.drive(suspect));
		verify(fx.tempBlocks, never()).place(anyString(), anyMap(), anyLong());

		fx.stars = 3;
		assertEquals(Decision.BARRIER, fx.drive(suspect));
	}

	@Test
	@DisplayName("4 b/s and exactly 6.0 b/s are not faster than Min_Speed; 6.1 is")
	void tooSlow_none() {
		assertEquals(Decision.NONE, fx.service.decide(suspect, fx.at(99.5, 0.5), fx.at(100.5, 0.5), 4.0));
		assertEquals(Decision.NONE, fx.service.decide(suspect, fx.at(99.5, 0.5), fx.at(100.5, 0.5), 6.0));
		verify(fx.tempBlocks, never()).place(anyString(), anyMap(), anyLong());

		assertEquals(Decision.BARRIER, fx.service.decide(suspect, fx.at(99.5, 0.5), fx.at(100.5, 0.5), 6.1));
	}

	@Test
	@DisplayName("Enabled false places nothing; enabled again it does")
	void disabled_none() {
		fx.settings = new RoadblockSettings(false, 3, 6.0, 40, 160, 8, 5, "SPRUCE_FENCE", 60, 2, 45,
		                                    RoadblockFixture.SHIPPED.roadMaterials(), RoadblockFixture.SHIPPED.spike());

		assertEquals(Decision.NONE, fx.drive(suspect));
		verify(fx.tempBlocks, never()).place(anyString(), anyMap(), anyLong());

		fx.settings = RoadblockFixture.SHIPPED;
		assertEquals(Decision.BARRIER, fx.drive(suspect));
	}

	@Test
	@DisplayName("one roadblock per suspect per Cooldown_Seconds (45 s from the placement); another suspect is not held back")
	void cooldownPerSuspect() {
		Player other = fx.patrol.player(100.5, 0.5);
		assertEquals(Decision.BARRIER, fx.drive(suspect));

		fx.advance(44_000L);
		assertEquals(Decision.NONE, fx.drive(suspect));
		assertEquals(Decision.BARRIER, fx.drive(other), "the cooldown is per suspect");

		fx.advance(1_000L);
		assertEquals(Decision.BARRIER, fx.drive(suspect));
	}

	@Test
	@DisplayName("a watched spot places nothing and spawns no cop, and burns no cooldown")
	void watchedSpot_skipped() {
		when(fx.spawner.watched(any())).thenReturn(true);

		assertEquals(Decision.NONE, fx.drive(suspect));
		verify(fx.tempBlocks, never()).place(anyString(), anyMap(), anyLong());
		verify(fx.spawner, never()).spawnAtLocation(any(), anyInt(), anyBoolean());

		when(fx.spawner.watched(any())).thenReturn(false);
		assertEquals(Decision.BARRIER, fx.drive(suspect));
	}

	@Test
	@DisplayName("no road 40 blocks ahead (a bend) places nothing and burns no cooldown")
	void noRoadAhead_none() {
		RoadTerrain real = fx.terrain;
		fx.terrain = RoadTerrain.straight("GRASS_BLOCK");

		assertEquals(Decision.NONE, fx.drive(suspect));
		verify(fx.tempBlocks, never()).place(anyString(), anyMap(), anyLong());

		fx.terrain = real;
		assertEquals(Decision.BARRIER, fx.drive(suspect));
	}

	@Test
	@DisplayName("a move that goes nowhere (from == to) or one in no world places nothing and does not throw")
	void zeroHeadingOrNullWorld_none() {
		assertEquals(Decision.NONE, fx.service.decide(suspect, fx.at(100.5, 0.5), fx.at(100.5, 0.5), 8.0));
		assertEquals(Decision.NONE, fx.service.decide(suspect, new Location(null, 99.5, 65, 0.5),
		                                              new Location(null, 100.5, 65, 0.5), 8.0));
		verify(fx.tempBlocks, never()).place(anyString(), anyMap(), anyLong());

		assertEquals(Decision.BARRIER, fx.drive(suspect), "control: a normal move");
	}

	@Test
	@DisplayName("TempBlocks refusing the set (null) leaves nothing staffed, answers NONE and burns no cooldown")
	void placeReturnsNull_none() {
		fx.placeFails = true;

		assertEquals(Decision.NONE, fx.drive(suspect));
		verify(fx.spawner, never()).spawnAtLocation(any(), anyInt(), anyBoolean());

		fx.placeFails = false;
		assertEquals(Decision.BARRIER, fx.drive(suspect));
	}

	@Test
	@DisplayName("a barrier material the server does not know (no block data) places nothing, spawns nobody, burns no cooldown")
	void unknownMaterial_none() {
		fx.unknownMaterials.add("SPRUCE_FENCE");

		assertEquals(Decision.NONE, fx.drive(suspect));
		verify(fx.tempBlocks, never()).place(anyString(), anyMap(), anyLong());
		verify(fx.spawner, never()).spawnAtLocation(any(), anyInt(), anyBoolean());

		fx.unknownMaterials.clear();
		fx.service.onClear(); // a reload forgets the rejected names (judge-fix r1 M6: unknown names are asked once)
		assertEquals(Decision.BARRIER, fx.drive(suspect));
	}

	@Test
	@DisplayName("four stars: a spike strip of 5 TRIPWIRE in column x 130, 60 s, owner spike, no staff, one strip registered")
	void fourStars_spikeInstead() {
		fx.stars = 4;

		assertEquals(Decision.SPIKE, fx.drive(suspect));

		Map<Location, BlockData> changes = placedChanges("spike", 63_750L);
		assertEquals(java.util.Set.copyOf(RoadblockFixture.column(130, -2, 2)), java.util.Set.copyOf(cells(changes)));
		for (BlockData blockData : changes.values()) {
			assertSame(fx.data.get("TRIPWIRE"), blockData);
		}
		verify(fx.spawner, never()).spawnAtLocation(any(), anyInt(), anyBoolean());
		assertEquals(1, fx.service.stripCount());
		assertEquals(0, fx.service.posted().size());
	}

	@Test
	@DisplayName("a watched strip spot is skipped too: nothing placed, no strip, and the next unwatched move lays it")
	void spikeWatched_skipped() {
		fx.stars = 4;
		when(fx.spawner.watched(any())).thenReturn(true);

		assertEquals(Decision.NONE, fx.drive(suspect));
		verify(fx.tempBlocks, never()).place(anyString(), anyMap(), anyLong());
		assertEquals(0, fx.service.stripCount());

		when(fx.spawner.watched(any())).thenReturn(false);
		assertEquals(Decision.SPIKE, fx.drive(suspect));
	}

	@Test
	@DisplayName("a spike cooldown is the same 45 s as the barrier's")
	void spikeCooldown() {
		fx.stars = 4;
		assertEquals(Decision.SPIKE, fx.drive(suspect));

		fx.advance(44_000L);
		assertEquals(Decision.NONE, fx.drive(suspect));

		fx.advance(1_000L);
		assertEquals(Decision.SPIKE, fx.drive(suspect));
	}

	@Test
	@DisplayName("a car crossing column x 130 after the strip went down is a hit, once; another car is hit too")
	void spikeHit_afterPlacement() {
		fx.stars = 4;
		fx.drive(suspect);
		org.bukkit.entity.Entity car   = org.mockito.Mockito.mock(org.bukkit.entity.Entity.class);
		org.bukkit.entity.Entity other = org.mockito.Mockito.mock(org.bukkit.entity.Entity.class);
		when(car.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
		when(other.getUniqueId()).thenReturn(java.util.UUID.randomUUID());

		assertTrue(fx.service.spikeHit(car, fx.at(120.5, 0.5), fx.at(140.5, 0.5)));
		assertFalse(fx.service.spikeHit(car, fx.at(120.5, 0.5), fx.at(140.5, 0.5)));
		assertTrue(fx.service.spikeHit(other, fx.at(120.5, 0.5), fx.at(140.5, 0.5)), "any car, not only the suspect's");
	}

	@Test
	@DisplayName("a car crossing the barrier column (no strip was laid) is no hit")
	void spikeHit_noStrip_false() {
		fx.drive(suspect);
		org.bukkit.entity.Entity car = org.mockito.Mockito.mock(org.bukkit.entity.Entity.class);
		when(car.getUniqueId()).thenReturn(java.util.UUID.randomUUID());

		assertFalse(fx.service.spikeHit(car, fx.at(130.5, 0.5), fx.at(150.5, 0.5)));
	}

	@Test
	@DisplayName("C-69 R6: only the line centre at the nearest distance (column x 140) is watched -> the barrier goes one step further out, column x 148, restore 60 s + 6 s travel")
	void watchedBarrierSpot_nextStepOut() {
		when(fx.spawner.watched(org.mockito.ArgumentMatchers.argThat(l -> l != null && l.getBlockX() == 140)))
				.thenReturn(true);

		assertEquals(Decision.BARRIER, fx.drive(suspect));

		Map<Location, BlockData> changes = placedChanges("roadblock", 66_000L);
		assertEquals(java.util.Set.copyOf(RoadblockFixture.column(148, -2, 2)), java.util.Set.copyOf(cells(changes)));
	}

	@Test
	@DisplayName("C-69 R6 for the strip: only the strip centre (column x 130) is watched -> the strip goes to column x 138, restore 60 s + 4.75 s travel")
	void watchedStripSpot_nextStepOut() {
		fx.stars = 4;
		when(fx.spawner.watched(org.mockito.ArgumentMatchers.argThat(l -> l != null && l.getBlockX() == 130)))
				.thenReturn(true);

		assertEquals(Decision.SPIKE, fx.drive(suspect));

		Map<Location, BlockData> changes = placedChanges("spike", 64_750L);
		assertEquals(java.util.Set.copyOf(RoadblockFixture.column(138, -2, 2)), java.util.Set.copyOf(cells(changes)));
		assertEquals(1, fx.service.stripCount());
	}

	/** Every number differs from the shipped one: Min_Stars 2, Distance 20, Width 3, Restore 30, Cooldown 20, spike Min_Stars 5, 15, 3, 15. */
	private static final RoadblockSettings CUSTOM = new RoadblockSettings(true, 2, 6.0, 20, 160, 8, 3, "SPRUCE_FENCE", 30, 2, 20,
	                                                                      RoadblockFixture.SHIPPED.roadMaterials(),
	                                                                      new RoadblockSettings.Spike(5, 15, 160, 8, 3,
	                                                                                                  "TRIPWIRE", 0.5, 50,
	                                                                                                  15));

	@Test
	@DisplayName("custom barrier settings drive the service: 3 cells in column x 120, 30 s, 20 s cooldown; four stars is still a barrier below the spike's Min_Stars 5")
	void customBarrierSettings_used() {
		fx.settings = CUSTOM;
		fx.stars    = 4;

		assertEquals(Decision.BARRIER, fx.drive(suspect));

		Map<Location, BlockData> changes = placedChanges("roadblock", 32_500L);
		assertEquals(java.util.Set.copyOf(RoadblockFixture.column(120, -1, 1)), java.util.Set.copyOf(cells(changes)));

		fx.advance(19_999L);
		assertEquals(Decision.NONE, fx.drive(suspect));
		fx.advance(1L);
		assertEquals(Decision.BARRIER, fx.drive(suspect));
	}

	@Test
	@DisplayName("custom Min_Stars 2: one star is nothing, two stars is a barrier (shipped needs three)")
	void customMinStars_used() {
		fx.settings = CUSTOM;
		fx.stars    = 1;
		assertEquals(Decision.NONE, fx.drive(suspect));

		fx.stars = 2;
		assertEquals(Decision.BARRIER, fx.drive(suspect));
	}

	@Test
	@DisplayName("custom spike settings drive the service: 3 TRIPWIRE in column x 115, 15 s; five stars lays it, the shared cooldown is the custom 20 s")
	void customSpikeSettings_used() {
		fx.settings = CUSTOM;
		fx.stars    = 5;

		assertEquals(Decision.SPIKE, fx.drive(suspect));

		Map<Location, BlockData> changes = placedChanges("spike", 16_875L);
		assertEquals(java.util.Set.copyOf(RoadblockFixture.column(115, -1, 1)), java.util.Set.copyOf(cells(changes)));
		for (BlockData blockData : changes.values()) {
			assertSame(fx.data.get("TRIPWIRE"), blockData);
		}

		fx.advance(19_999L);
		assertEquals(Decision.NONE, fx.drive(suspect));
		fx.advance(1L);
		assertEquals(Decision.SPIKE, fx.drive(suspect));
	}
}

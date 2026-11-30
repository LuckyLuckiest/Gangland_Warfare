package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockService.Decision;
import org.luckyraven.gangland.copsncrooks.world.TempBlockSet;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 lane roadblocks, judge-fix r1: staff cease-fire, empty placed set (M1), broken strip block (M2), diagonal line
 * width (M3), staff spot air and floor (M4), road material names (M5), unknown material asked once (M6).
 */
@DisplayName("Roadblocks - judge-fix r1")
class RoadblockJudgeFixR1Test {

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

	private List<String> spots() {
		List<String> spots = new ArrayList<>();
		fx.spawnedAt.forEach(spot -> spots.add(RoadblockFixture.cell(spot)));
		return spots;
	}

	@Test
	@DisplayName("the suspect's cease-fire: a staff cop is ticked with null (no target), not with the suspect")
	void sweep_ceaseFire_ticksNull() {
		assertEquals(Decision.BARRIER, fx.drive(suspect));
		fx.service.setCeaseFire(id -> true);

		fx.service.sweep();

		for (CopNpc cop : fx.spawned) {
			verify(cop).tick((LivingEntity) null);
			verify(cop, never()).tick(suspect);
		}
	}

	@Test
	@DisplayName("no cease-fire: the staff cop is still ticked with the suspect")
	void sweep_noCeaseFire_ticksSuspect() {
		assertEquals(Decision.BARRIER, fx.drive(suspect));
		fx.service.setCeaseFire(id -> false);

		fx.service.sweep();

		for (CopNpc cop : fx.spawned) {
			verify(cop).tick(suspect);
		}
	}

	@Test
	@DisplayName("a place that changed nothing (empty set, failed snapshot) is NONE: no staff, no cooldown, no strip")
	void emptyPlacedSet_none() {
		when(fx.tempBlocks.place(anyString(), anyMap(), anyLong()))
				.thenAnswer(inv -> new TempBlockSet(1L, inv.getArgument(0), List.of(),
				                                    fx.patrol.clock[0] + (long) inv.getArgument(2)));

		assertEquals(Decision.NONE, fx.drive(suspect));
		assertEquals(0, fx.spawned.size());
		assertEquals(0, fx.service.posted().size());

		fx.stars = 4;
		assertEquals(Decision.NONE, fx.drive(suspect), "no cooldown ran and a strip with no blocks is not laid");
		assertEquals(0, fx.service.stripCount());
	}

	@Test
	@DisplayName("a strip block that is no longer a temporary change (broken by a player) does not spike a car")
	void brokenStripBlock_noSpike() {
		fx.stars = 4;
		assertEquals(Decision.SPIKE, fx.drive(suspect));
		when(fx.tempBlocks.isTemporary(any())).thenReturn(false);

		org.bukkit.entity.Entity car = mock(org.bukkit.entity.Entity.class);
		when(car.getUniqueId()).thenReturn(UUID.randomUUID());

		assertFalse(fx.service.spikeHit(car, fx.at(120.5, 0.5), fx.at(140.5, 0.5)));
	}

	@Test
	@DisplayName("a diagonal heading still lays Width distinct cells (45 degrees collapsed 5 to 3)")
	void diagonalHeading_widthDistinct() {
		RoadTerrain open = new RoadTerrain().fill(0, 400, 64, 0, 400, "GRAY_CONCRETE");

		List<RoadFinder.Cell> cells = RoadFinder.line(open, 99.5, 99.5, 100.5, 65.0, 100.5, 40, 5, List.of());

		assertEquals(5, new HashSet<>(cells).size(), "cells: " + cells);
	}

	@Test
	@DisplayName("staff never spawn where the spot is blocked: a solid block in the spot skips that cop")
	void staffSpot_blocked_skipped() {
		fx.terrain.set(141, 65, -2, "STONE");

		assertEquals(Decision.BARRIER, fx.drive(suspect));

		assertEquals(List.of("141,65,2"), spots());
	}

	@Test
	@DisplayName("staff never spawn over a hole: a spot with no floor under it skips that cop")
	void staffSpot_noFloor_skipped() {
		fx.terrain.set(141, 64, 2, "AIR");

		assertEquals(Decision.BARRIER, fx.drive(suspect));

		assertEquals(List.of("141,65,-2"), spots());
	}

	@Test
	@DisplayName("Road_Materials names are normalised (trimmed, upper-case) so a lower-case name matches the terrain")
	void roadMaterials_normalised() {
		RoadblockSettings s = RoadblockFixture.SHIPPED;
		RoadblockSettings lower = new RoadblockSettings(s.enabled(), s.minStars(), s.minSpeed(), s.distanceAhead(), s.maxDistanceAhead(), s.searchStep(),
		                                                s.width(), s.barrierMaterial(), s.restoreSeconds(),
		                                                s.staffCops(), s.cooldownSeconds(),
		                                                List.of(" gray_concrete ", "stone"), s.spike());

		assertEquals(List.of("GRAY_CONCRETE", "STONE"), lower.roadMaterials());
	}

	@Test
	@DisplayName("an unknown material is asked of the block-data factory once, not on every move")
	void unknownMaterial_askedOnce() {
		AtomicInteger asked   = new AtomicInteger();
		Set<String>   unknown = Set.of("SPRUCE_FENCE");
		RoadblockService service = new RoadblockService(fx.plugin, () -> fx.settings, fx.tempBlocks, fx.spawner,
		                                                fx.marks, player -> 3, name -> {
			asked.incrementAndGet();
			return unknown.contains(name) ? null : mock(BlockData.class);
		}, w -> fx.terrain, () -> fx.patrol.clock[0]);

		for (int i = 0; i < 3; i++) {
			assertEquals(Decision.NONE, service.decide(suspect, fx.at(99.5, 0.5), fx.at(100.5, 0.5), 8.0));
		}

		assertEquals(1, asked.get());
	}
}

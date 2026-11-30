package org.luckyraven.gangland.copsncrooks.world;

import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.block.Container;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.world.TempBlockFixture.MemoryRepository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Lane tempblocks, P-TB-1, P-TB-4, P-TB-6: {@link TempBlockService} place / timer restore / early restore / overlap.
 */
@DisplayName("TempBlockService - snapshot before the change, exact restore, first original wins")
class TempBlockServiceTest {

	private static final long DELAY = 30_000L;

	private TempBlockFixture fx;
	private MemoryRepository repository;
	private TempBlockService service;
	private BlockData        fence;
	private BlockData        tripwire;

	@BeforeEach
	void setUp() {
		fx         = new TempBlockFixture();
		repository = fx.repository;
		service    = new TempBlockService(repository, fx.clock::get);
		fence      = fx.data("minecraft:oak_fence[east=false,north=false,south=false,waterlogged=false,west=false]");
		tripwire   = fx.data("minecraft:tripwire");
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	private Map<Location, BlockData> changes(BlockData data, int... xs) {
		Map<Location, BlockData> map = new LinkedHashMap<>();
		for (int x : xs) {
			map.put(fx.loc(x, 64, 0), data);
		}
		return map;
	}

	@Test
	@DisplayName("place saves every snapshot row first, then changes the block without physics")
	void place_snapshotsThenChanges() {
		long before = fx.clock.get();

		TempBlockSet set = service.place("roadblock", changes(fence, 1, 2, 3), DELAY);

		assertEquals(3, set.blocks().size());
		assertEquals("roadblock", set.owner());
		assertEquals(before + DELAY, set.restoreAtMillis());
		List<String> events = fx.events;
		assertEquals(6, events.size());
		int saves = 0;
		int sets  = 0;
		for (String event : events) {
			if (event.startsWith("save:")) {
				saves++;
			} else if (event.startsWith("set:")) {
				sets++;
				assertTrue(sets <= saves, "a block was changed before its row was saved (P-TB-6): " + events);
			}
		}
		assertEquals(3, sets);
		for (String write : fx.writes()) {
			assertTrue(write.endsWith(fence.getAsString()), write);
		}
		verify(fx.block(1, 64, 0)).setBlockData(fence, false);
	}

	@Test
	@DisplayName("each row keeps the world, coordinates, owner, original block data and the due time")
	void place_rowsCarryTheSnapshot() {
		fx.setCurrent(5, 64, 0, "minecraft:oak_stairs[facing=east,half=top]");

		TempBlockSet set = service.place("breaker", changes(fence, 5), DELAY);

		assertEquals(1, repository.rows.size());
		TempBlockRow row = repository.rows.values().iterator().next();
		assertEquals(new BlockKey("world", 5, 64, 0), row.key());
		assertEquals("minecraft:oak_stairs[facing=east,half=top]", row.originalData());
		assertEquals("breaker", row.owner());
		assertEquals(set.restoreAtMillis(), row.restoreAtMillis());
		assertEquals(set.id(), row.setId());
		assertEquals(1, service.pendingBlocks());
	}

	@Test
	@DisplayName("two sets get different ids")
	void place_setIdsAreDistinct() {
		TempBlockSet first  = service.place("a", changes(fence, 1), DELAY);
		TempBlockSet second = service.place("a", changes(fence, 2), DELAY);

		assertNotEquals(first.id(), second.id());
	}

	@Test
	@DisplayName("a snapshot that cannot be saved leaves the block alone and out of the set")
	void place_failedSave_blockNotChanged() {
		repository.failSave = true;

		TempBlockSet set = service.place("roadblock", changes(fence, 1), DELAY);

		assertTrue(set.blocks().isEmpty());
		assertTrue(fx.writes().isEmpty(), "no row means no change to the world (P-TB-6)");
		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(1, 64, 0));
		assertFalse(service.isTemporary(fx.block(1, 64, 0)));
	}

	@Test
	@DisplayName("a location without a world is skipped, the others are placed")
	void place_nullWorldSkipped() {
		Map<Location, BlockData> map = new LinkedHashMap<>();
		map.put(new Location(null, 9, 64, 9), fence);
		map.put(fx.loc(1, 64, 0), fence);

		TempBlockSet set = service.place("roadblock", map, DELAY);

		assertEquals(1, set.blocks().size());
		assertEquals(1, repository.rows.size());
	}

	@Test
	@DisplayName("no changes: an empty set, no row, no write")
	void place_emptyChanges() {
		TempBlockSet set = service.place("roadblock", Map.of(), DELAY);

		assertTrue(set.blocks().isEmpty());
		assertTrue(fx.events.isEmpty());
	}

	@Test
	@DisplayName("before the due time the tick does nothing; after it the original comes back and the row goes")
	void timerRestore_restoresOriginalExactly() {
		fx.setCurrent(1, 64, 0, "minecraft:oak_stairs[facing=east,half=top]");
		service.place("roadblock", changes(fence, 1), DELAY);
		fx.events.clear();

		fx.clock.addAndGet(DELAY - 1);
		service.tick();
		assertTrue(fx.events.isEmpty(), "not due yet: " + fx.events);

		fx.clock.addAndGet(1);
		service.tick();

		assertEquals("minecraft:oak_stairs[facing=east,half=top]", fx.currentOf(1, 64, 0));
		assertEquals(2, fx.events.size(), fx.events.toString());
		assertTrue(fx.events.get(0).startsWith("set:1,64,0:"), "the original is written first: " + fx.events);
		assertTrue(fx.events.get(1).startsWith("delete:"), "the row goes only after the block is back (P-TB-6)");
		assertTrue(repository.rows.isEmpty());
		assertEquals(0, service.pendingBlocks());
	}

	@Test
	@DisplayName("placing over a block that is already temporary keeps the FIRST original (P-TB-4)")
	void overlap_keepsFirstOriginal() {
		service.place("roadblock", changes(fence, 1), DELAY);
		service.place("breaker", changes(tripwire, 1), DELAY);

		assertEquals(1, repository.rows.size(), "one row per block");
		assertEquals(TempBlockFixture.ORIGINAL, repository.rows.values().iterator().next().originalData());

		fx.clock.addAndGet(DELAY + 1);
		service.tick();

		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(1, 64, 0), "restore writes STONE, never the fence");
		assertTrue(repository.rows.isEmpty());
	}

	@Test
	@DisplayName("a temp block a player broke (now air) still gets its original back at the due time (P-TB-5)")
	void brokenTempBlock_originalStillComesBack() {
		service.place("roadblock", changes(fence, 1), DELAY);
		fx.setCurrent(1, 64, 0, "minecraft:air");   // the player broke the fence; the listener only stopped the drops
		fx.clock.addAndGet(DELAY + 1);

		service.tick();

		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(1, 64, 0));
		assertTrue(repository.rows.isEmpty());
		assertEquals(0, service.pendingBlocks());
	}

	@Test
	@DisplayName("overlap: the newest set owns the block, so restoring the FIRST set leaves it and its row alone")
	void overlap_restoreOfFirstSetLeavesTakenBlock() {
		TempBlockSet first  = service.place("roadblock", changes(fence, 1, 2), DELAY);
		TempBlockSet second = service.place("breaker", changes(tripwire, 2, 3), DELAY);
		fx.events.clear();

		service.restore(first);

		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(1, 64, 0), "block 1 was only in the first set");
		assertEquals(tripwire.getAsString(), fx.currentOf(2, 64, 0), "block 2 now belongs to the second set");
		assertEquals(1L, fx.writes().size(), fx.events.toString());
		assertTrue(service.isTemporary(fx.block(2, 64, 0)));
		assertEquals(2, repository.rows.size(), "rows of block 2 and 3 remain");

		service.restore(second);

		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(2, 64, 0), "restore writes the FIRST original, never the fence");
		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(3, 64, 0));
		assertTrue(repository.rows.isEmpty());
		assertEquals(0, service.pendingBlocks());
	}

	@Test
	@DisplayName("restore(set) restores now, forgets the rows; a second call writes nothing")
	void earlyRestore_restoresAndForgetsSet() {
		TempBlockSet set = service.place("roadblock", changes(fence, 1, 2), DELAY);
		fx.events.clear();

		service.restore(set);

		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(1, 64, 0));
		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(2, 64, 0));
		assertTrue(repository.rows.isEmpty());
		assertEquals(2, fx.writes().size());

		fx.events.clear();
		service.restore(set);

		assertTrue(fx.events.isEmpty(), "second call is a no-op: " + fx.events);
	}

	@Test
	@DisplayName("restore(set) on a block whose chunk is unloaded keeps the row for the chunk load")
	void earlyRestore_unloadedChunkKeepsRow() {
		TempBlockSet set = service.place("roadblock", changes(fence, 1), DELAY);
		fx.unloadChunk(0, 0);
		fx.events.clear();

		service.restore(set);

		assertTrue(fx.writes().isEmpty());
		assertEquals(1, repository.rows.size());
	}

	@Test
	@DisplayName("isTemporary is true after place and false after the restore; other blocks are never temporary")
	void isTemporary_trueOnlyWhileHeld() {
		TempBlockSet set = service.place("roadblock", changes(fence, 1), DELAY);

		assertTrue(service.isTemporary(fx.block(1, 64, 0)));
		assertFalse(service.isTemporary(fx.block(2, 64, 0)));

		service.restore(set);

		assertFalse(service.isTemporary(fx.block(1, 64, 0)));
	}

	@Test
	@DisplayName("after the timer no row and no cached block remain")
	void restore_doesNotLeakRowsAfterTimer() {
		service.place("roadblock", changes(fence, 1, 2), DELAY);
		fx.clock.addAndGet(DELAY);
		service.tick();

		assertEquals(0, service.pendingBlocks());
		assertTrue(repository.rows.isEmpty());
	}

	@Test
	@DisplayName("startTask schedules ONE synchronous repeating task every 20 ticks and never an async one")
	@SuppressWarnings("deprecation")
	void startTask_schedulesSyncEveryTwentyTicks() {
		JavaPlugin      plugin    = mock(JavaPlugin.class);
		Server          server    = mock(Server.class);
		BukkitScheduler scheduler = mock(BukkitScheduler.class);
		BukkitTask      task      = mock(BukkitTask.class);
		when(plugin.getServer()).thenReturn(server);
		when(server.getScheduler()).thenReturn(scheduler);
		when(scheduler.runTaskTimer(any(JavaPlugin.class), any(Runnable.class), anyLong(), anyLong())).thenReturn(task);

		service.startTask(plugin);

		verify(scheduler, times(1)).runTaskTimer(eq(plugin), any(Runnable.class), eq(20L), eq(20L));
		verify(scheduler, never()).runTaskTimerAsynchronously(any(JavaPlugin.class), any(Runnable.class), anyLong(),
		                                                      anyLong());
	}

	@Test
	@DisplayName("M5: a container (chest) is never replaced: its contents would drop and the restore bring back an empty chest")
	void place_skipsContainers() {
		when(fx.block(1, 64, 0).getState()).thenReturn(mock(Container.class));

		TempBlockSet set = service.place("breaker", changes(fence, 1, 2), DELAY);

		assertEquals(1, set.blocks().size(), "only the plain block is placed");
		assertEquals(fx.loc(2, 64, 0), set.blocks().get(0));
		assertEquals(1, service.pendingBlocks());
		assertFalse(service.isTemporary(fx.block(1, 64, 0)));
		verify(fx.block(1, 64, 0), never()).setBlockData(any(BlockData.class), eq(false));
	}

	@Test
	@DisplayName("C-63: place writes the whole set in ONE transaction, every row before the first block change")
	void place_writesTheSetInOneTransaction() {
		service.place("breaker", changes(fence, 1, 2, 3), DELAY);

		assertEquals(List.of(3), repository.saveBatches, "one saveSet of 3 rows");
		assertEquals(0, repository.singleWrites, "no per-row save/delete call");
		int firstSet = -1;
		int lastSave = -1;
		for (int i = 0; i < fx.events.size(); i++) {
			String event = fx.events.get(i);
			if (event.startsWith("set:") && firstSet < 0) {
				firstSet = i;
			}
			if (event.startsWith("save:")) {
				lastSave = i;
			}
		}
		assertTrue(lastSave >= 0 && lastSave < firstSet, "rows saved before the first change: " + fx.events);
	}

	@Test
	@DisplayName("C-63: a restore pass deletes its rows in ONE batch, after every original is written back")
	void restore_deletesThePassInOneBatch() {
		service.place("breaker", changes(fence, 1, 2, 3), DELAY);
		fx.events.clear();
		fx.clock.addAndGet(DELAY + 1);

		service.tick();

		assertEquals(List.of(3), repository.deleteBatches, "one deleteRows of 3 rows");
		assertEquals(0, repository.singleWrites, "no per-row save/delete call");
		int lastSet     = -1;
		int firstDelete = Integer.MAX_VALUE;
		for (int i = 0; i < fx.events.size(); i++) {
			String event = fx.events.get(i);
			if (event.startsWith("set:")) {
				lastSet = i;
			}
			if (event.startsWith("delete:")) {
				firstDelete = Math.min(firstDelete, i);
			}
		}
		assertEquals(3, fx.writesOf(TempBlockFixture.ORIGINAL));
		assertTrue(lastSet < firstDelete, "all 3 originals written before the first delete: " + fx.events);
	}

	@Test
	@DisplayName("B1 minor 1: any tile entity (a sign) is never replaced, not only containers: its text would be lost")
	void place_skipsTileStates() {
		when(fx.block(1, 64, 0).getState()).thenReturn(mock(org.bukkit.block.Sign.class));

		TempBlockSet set = service.place("breaker", changes(fence, 1, 2), DELAY);

		assertEquals(1, set.blocks().size(), "only the plain block is placed");
		assertFalse(service.isTemporary(fx.block(1, 64, 0)));
		verify(fx.block(1, 64, 0), never()).setBlockData(any(BlockData.class), eq(false));
	}
}

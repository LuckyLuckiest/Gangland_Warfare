package org.luckyraven.gangland.copsncrooks.world;

import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lane tempblocks, P-TB-1, P-TB-2, P-TB-3: when and in what order rows come back - the per-tick cap, a failing
 * block, an unloaded chunk, the startup pass, the shutdown pass and a reload.
 */
@DisplayName("TempBlockService restore order - cap, isolation, chunk load, startup, shutdown")
class TempBlockRestoreOrderTest {

	private static final long DELAY = 30_000L;

	private TempBlockFixture fx;
	private MemoryRepository repository;
	private TempBlockService service;
	private BlockData        fence;

	@BeforeEach
	void setUp() {
		fx         = new TempBlockFixture();
		repository = fx.repository;
		service    = new TempBlockService(repository, fx.clock::get);
		fence      = fx.data("minecraft:oak_fence");
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	private Map<Location, BlockData> line(int fromX, int count) {
		Map<Location, BlockData> map = new LinkedHashMap<>();
		for (int i = 0; i < count; i++) {
			map.put(fx.loc(fromX + i, 64, 0), fence);
		}
		return map;
	}

	private long restoredWrites() {
		return fx.writesOf(TempBlockFixture.ORIGINAL);
	}

	private TempBlockRow row(long id, int x, long restoreAt) {
		return new TempBlockRow(id, 1L, new BlockKey("world", x, 64, 0), TempBlockFixture.ORIGINAL, "roadblock",
		                        restoreAt);
	}

	@Test
	@DisplayName("shutdown: block 2 of 3 throws - blocks 1 and 3 are restored, row 2 stays (P-TB-2)")
	void oneFailingBlockDoesNotStopOthers() {
		service.place("roadblock", line(1, 3), DELAY);
		fx.failWrites(2, 64, 0);
		fx.events.clear();

		service.onShutdown();

		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(1, 64, 0));
		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(3, 64, 0));
		assertEquals("minecraft:oak_fence", fx.currentOf(2, 64, 0), "the failing block was never written");
		assertEquals(1, repository.rows.size(), "only the failed row is kept");
		assertEquals(2, repository.rows.values().iterator().next().key().x());
		assertEquals(2L, fx.events.stream().filter(event -> event.startsWith("delete:")).count(),
		             "rows 1 and 3 were deleted: " + fx.events);
	}

	@Test
	@DisplayName("a corrupt original_data string is isolated too: the other blocks still come back")
	void corruptOriginalDoesNotStopOthers() {
		fx.setCurrent(1, 64, 0, "minecraft:oak_fence");   // not stone: the asserts below prove a real write (J6)
		fx.setCurrent(3, 64, 0, "minecraft:oak_fence");
		repository.seed(row(1, 1, 0));
		repository.seed(new TempBlockRow(2, 1L, new BlockKey("world", 2, 64, 0), "corrupt-data", "roadblock", 0));
		repository.seed(row(3, 3, 0));
		service.onInitialize(true);

		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(1, 64, 0));
		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(3, 64, 0));
		assertEquals(1, repository.rows.size(), "the corrupt row is kept, not deleted");
		assertEquals(1, service.pendingBlocks());
	}

	@Test
	@DisplayName("due time but the chunk is unloaded: no restore, the row stays; the chunk load restores it (P-TB-3)")
	void unloadedChunk_rowKeptUntilChunkLoad() {
		service.place("roadblock", line(1, 1), DELAY);
		fx.unloadChunk(0, 0);
		fx.events.clear();
		fx.clock.addAndGet(DELAY + 1);

		service.tick();

		assertEquals(0, restoredWrites());
		assertEquals(1, repository.rows.size());
		assertEquals(1, service.pendingBlocks());

		fx.loadChunk(0, 0);
		service.onChunkLoad("world", 0, 0);

		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(1, 64, 0));
		assertTrue(repository.rows.isEmpty());
	}

	@Test
	@DisplayName("a chunk load restores a row that is not even due yet (a temp block never outlives its chunk)")
	void chunkLoad_restoresNotYetDueRows() {
		service.place("roadblock", line(1, 1), DELAY);
		fx.unloadChunk(0, 0);
		fx.loadChunk(0, 0);

		service.onChunkLoad("world", 0, 0);

		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(1, 64, 0));
		assertTrue(repository.rows.isEmpty());
	}

	@Test
	@DisplayName("a chunk load only restores the rows of that chunk")
	void chunkLoad_leavesOtherChunksAlone() {
		Map<Location, BlockData> map = new LinkedHashMap<>();
		map.put(fx.loc(1, 64, 0), fence);
		map.put(fx.loc(40, 64, 0), fence);
		service.place("roadblock", map, DELAY);

		service.onChunkLoad("world", 0, 0);

		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(1, 64, 0));
		assertEquals("minecraft:oak_fence", fx.currentOf(40, 64, 0));
		assertEquals(1, repository.rows.size());
	}

	@Test
	@DisplayName("startup with 2 rows (loaded chunk, unloaded chunk), both due in the future: the loaded one is restored now")
	void startup_restoresLoadedRowsImmediately() {
		long future = fx.clock.get() + 10 * DELAY;
		fx.unloadChunk(10, 0);
		repository.seed(row(1, 1, future));
		repository.seed(row(2, 170, future));
		fx.setCurrent(1, 64, 0, "minecraft:oak_fence");
		fx.setCurrent(170, 64, 0, "minecraft:oak_fence");

		service.onInitialize(true);

		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(1, 64, 0));
		assertEquals("minecraft:oak_fence", fx.currentOf(170, 64, 0));
		assertEquals(1, repository.rows.size());
		assertEquals(170, repository.rows.values().iterator().next().key().x());
		assertEquals(1, service.pendingBlocks());

		fx.loadChunk(10, 0);
		service.onChunkLoad("world", 10, 0);

		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(170, 64, 0));
		assertTrue(repository.rows.isEmpty());
	}

	@Test
	@DisplayName("startup with a row in a world that is not loaded: the row is kept, nothing throws")
	void startup_unknownWorldKeepsRow() {
		repository.seed(new TempBlockRow(7, 1L, new BlockKey("ghost_world", 1, 64, 0), TempBlockFixture.ORIGINAL,
		                                 "roadblock", 0));

		service.onInitialize(true);

		assertEquals(1, repository.rows.size());
		assertEquals(1, service.pendingBlocks());
		assertTrue(fx.writes().isEmpty());
	}

	@Test
	@DisplayName("C-63: 250 due: one delete batch per tick, [200] then [200, 50]")
	void capPerTick_oneDeleteBatchPerTick() {
		service.place("roadblock", line(0, 250), DELAY);
		fx.clock.addAndGet(DELAY + 1);

		service.tick();
		assertEquals(List.of(TempBlockService.MAX_RESTORES_PER_TICK), repository.deleteBatches);

		service.tick();
		assertEquals(List.of(TempBlockService.MAX_RESTORES_PER_TICK, 50), repository.deleteBatches);
	}

	@Test
	@DisplayName("250 blocks due at once: 200 on the first tick, the other 50 on the second")
	void capPerTick() {
		service.place("roadblock", line(0, 250), DELAY);
		fx.clock.addAndGet(DELAY + 1);
		fx.events.clear();

		service.tick();
		assertEquals(TempBlockService.MAX_RESTORES_PER_TICK, restoredWrites());
		assertEquals(50, service.pendingBlocks());

		service.tick();
		assertEquals(250, restoredWrites());
		assertEquals(0, service.pendingBlocks());
		assertTrue(repository.rows.isEmpty());
	}

	@Test
	@DisplayName("due sets come back in set id order")
	void dueSetsRestoredInIdOrder() {
		// The FIRST set sits at the HIGHER x: a hash-order or x-order walk gives the opposite of set order (J2).
		TempBlockSet first  = service.place("a", line(10, 2), DELAY);
		TempBlockSet second = service.place("b", line(1, 2), DELAY);
		assertTrue(first.id() < second.id());
		fx.clock.addAndGet(DELAY + 1);
		fx.events.clear();

		service.tick();

		List<String> writes = fx.writes();
		assertEquals(4, writes.size());
		assertTrue(writes.get(0).startsWith("set:10,64,0:"), writes.toString());
		assertTrue(writes.get(1).startsWith("set:11,64,0:"), writes.toString());
		assertTrue(writes.get(2).startsWith("set:1,64,0:"), writes.toString());
		assertTrue(writes.get(3).startsWith("set:2,64,0:"), writes.toString());
	}

	@Test
	@DisplayName("a due row whose chunk is unloaded never uses the per-tick cap: the loaded rows behind it still come back")
	void capPerTick_unloadedRowsDoNotStarve() {
		service.place("roadblock", line(0, 250), DELAY);   // x 0..249, chunks 0..15
		for (int chunkX = 0; chunkX <= 12; chunkX++) {
			fx.unloadChunk(chunkX, 0);                     // x 0..207: the 208 OLDEST rows
		}
		fx.clock.addAndGet(DELAY + 1);
		fx.events.clear();

		service.tick();

		assertEquals(42, restoredWrites(), "x 208..249 are loaded and must not wait behind 208 unloaded rows");
		assertEquals(208, service.pendingBlocks());
		assertEquals(208, repository.rows.size());
	}

	@Test
	@DisplayName("200 old rows that keep failing never block the newer ones; a later restore still retries them")
	void capPerTick_failingRowsDoNotStarve() {
		TempBlockSet set = service.place("roadblock", line(0, 250), DELAY);
		for (int x = 0; x < 200; x++) {
			fx.failWrites(x, 64, 0);
		}
		fx.clock.addAndGet(DELAY + 1);
		fx.events.clear();

		service.tick();
		assertEquals(0, restoredWrites(), "the 200 oldest rows all fail and use the whole cap");

		service.tick();
		assertEquals(50, restoredWrites(), "the failed rows are skipped by the tick for the session");
		assertEquals(200, service.pendingBlocks());

		service.tick();
		assertEquals(50, restoredWrites());

		for (int x = 0; x < 200; x++) {
			fx.healWrites(x, 64, 0);
		}
		service.restore(set);

		assertEquals(250, restoredWrites(), "an explicit restore retries the failed rows");
		assertEquals(0, service.pendingBlocks());
		assertTrue(repository.rows.isEmpty());
	}

	@Test
	@DisplayName("chunk coordinates are floor-shifted: block (-1,-1) is chunk (-1,-1), never chunk (0,0)")
	void chunkLoad_negativeCoordinates() {
		Map<Location, BlockData> map = new LinkedHashMap<>();
		map.put(fx.loc(-1, 64, -1), fence);
		map.put(fx.loc(-17, 64, -16), fence);
		service.place("roadblock", map, DELAY);

		service.onChunkLoad("world", 0, 0);
		assertEquals(2, repository.rows.size(), "chunk (0,0) holds neither block");

		service.onChunkLoad("world", -1, -1);
		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(-1, 64, -1));
		assertEquals("minecraft:oak_fence", fx.currentOf(-17, 64, -16));
		assertEquals(1, repository.rows.size());

		service.onChunkLoad("world", -2, -1);
		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(-17, 64, -16));
		assertTrue(repository.rows.isEmpty());
	}

	@Test
	@DisplayName("shutdown restores every loaded-chunk row, due or not, and keeps the unloaded ones (P-TB-2)")
	void shutdown_restoresLoadedKeepsUnloaded() {
		Map<Location, BlockData> map = new LinkedHashMap<>();
		map.put(fx.loc(1, 64, 0), fence);
		map.put(fx.loc(170, 64, 0), fence);
		service.place("roadblock", map, 100 * DELAY);
		fx.unloadChunk(10, 0);

		service.onShutdown();

		assertEquals(TempBlockFixture.ORIGINAL, fx.currentOf(1, 64, 0));
		assertEquals("minecraft:oak_fence", fx.currentOf(170, 64, 0));
		assertEquals(1, repository.rows.size());
	}

	@Test
	@DisplayName("reload: shutdown then onInitialize(false) restores once, holds nothing twice")
	void reload_doesNotRestoreTwice() {
		service.place("roadblock", line(1, 2), DELAY);

		service.onShutdown();
		long afterShutdown = restoredWrites();
		service.onInitialize(false);

		assertEquals(2, afterShutdown);
		assertEquals(2, restoredWrites());
		assertEquals(0, service.pendingBlocks());
		assertFalse(service.isTemporary(fx.block(1, 64, 0)));
	}

	@Test
	@DisplayName("a row loaded at startup counts as temporary until it is restored")
	void startup_unloadedRowIsTemporary() {
		fx.unloadChunk(10, 0);
		repository.seed(row(2, 170, fx.clock.get() + DELAY));

		service.onInitialize(true);

		assertTrue(service.isTemporary(fx.block(170, 64, 0)));
	}
}

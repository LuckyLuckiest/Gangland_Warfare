package org.luckyraven.gangland.copsncrooks.database;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.world.BlockKey;
import org.luckyraven.gangland.copsncrooks.world.TempBlockRow;
import org.luckyraven.keystone.persistence.database.DatabaseHandler;
import org.luckyraven.keystone.persistence.database.backend.SqliteBackend;
import org.luckyraven.keystone.persistence.database.schema.TableSchemas;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.testkit.DbFiles;
import org.luckyraven.keystone.testkit.PluginMocks;
import org.luckyraven.keystone.testkit.SqliteDbs;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

/** Lane tempblocks, P-TB-6: the snapshot rows survive in a real SQLite table, original block data included. */
@DisplayName("TempBlockRepository: real SQLite through the DatabaseBackend SPI")
class TempBlockRepositoryTest {

	private static final String STAIRS = "minecraft:oak_stairs[facing=east,half=top,shape=straight,waterlogged=false]";

	@TempDir(cleanup = CleanupMode.NEVER)   // Windows: Hikari/SQLite holds the .db handle past the test
	Path tempDir;

	private SqliteBackend       backend;
	private SqliteBackend       brokenBackend;
	private TempBlockRepository repository;

	@BeforeEach
	void setUp() throws SQLException {
		backend = new SqliteBackend();
		backend.connect(SqliteDbs.file(tempDir.resolve("tempblock.db")));
		backend.applySchema(TableSchemas.fromTable(new TempBlockTable()));

		repository = new TempBlockRepository(PluginMocks.plugin(tempDir), mock(DatabaseHandler.class), backend);
	}

	@AfterEach
	void tearDown() {
		backend.disconnect();
		if (brokenBackend != null) {
			brokenBackend.disconnect();
		}
		DbFiles.release(tempDir);
	}

	private static TempBlockRow row(long id, long setId, String world, int x, int y, int z, String data) {
		return new TempBlockRow(id, setId, new BlockKey(world, x, y, z), data, "roadblock", 1_700_000_123_456L);
	}

	@Test
	@DisplayName("a saved row round-trips world, xyz, original_data, owner, restore_at and the set id")
	void roundTrip_keepsOriginalData() {
		TempBlockRow saved = row(5L, 3L, "world_nether", -12, -60, 301, STAIRS);

		repository.save(saved);
		Collection<TempBlockRow> loaded = repository.loadAll();

		assertEquals(1, loaded.size());
		assertEquals(saved, loaded.iterator().next());
	}

	@Test
	@DisplayName("saving the same row id again updates it, it does not add a second row")
	void saveTwice_upserts() {
		repository.save(row(5L, 3L, "world", 1, 64, 1, "minecraft:stone"));
		repository.save(new TempBlockRow(5L, 4L, new BlockKey("world", 1, 64, 1), "minecraft:stone", "breaker", 9L));

		Collection<TempBlockRow> loaded = repository.loadAll();

		assertEquals(1, loaded.size());
		TempBlockRow only = loaded.iterator().next();
		assertEquals(4L, only.setId());
		assertEquals("breaker", only.owner());
		assertEquals(9L, only.restoreAtMillis());
	}

	@Test
	@DisplayName("delete removes only that row")
	void delete_removesOneRow() {
		repository.save(row(1L, 1L, "world", 1, 64, 1, "minecraft:stone"));
		repository.save(row(2L, 1L, "world", 2, 64, 1, "minecraft:dirt"));

		repository.delete(row(1L, 1L, "world", 1, 64, 1, "minecraft:stone"));

		Collection<TempBlockRow> loaded = repository.loadAll();
		assertEquals(1, loaded.size());
		assertEquals(2L, loaded.iterator().next().id());
	}

	@Test
	@DisplayName("an empty table loads nothing")
	void emptyLoad() {
		assertTrue(repository.loadAll().isEmpty());
	}

	/**
	 * A repository over an ENABLED plugin whose async scheduler only queues: the live-server shape, where the base
	 * class would hand every write to a worker thread (J1).
	 */
	private TempBlockRepository liveRepository(BukkitStatics bukkit, List<Runnable> queued, SqliteBackend target) {
		doAnswer(invocation -> {
			queued.add(invocation.getArgument(1, Runnable.class));
			return mock(BukkitTask.class);
		}).when(bukkit.scheduler()).runTaskAsynchronously(any(Plugin.class), any(Runnable.class));
		bukkit.statics().when(Bukkit::isPrimaryThread).thenReturn(true);
		return new TempBlockRepository(PluginMocks.enabledPlugin(tempDir), mock(DatabaseHandler.class), target);
	}

	@Test
	@DisplayName("while the plugin is enabled save and delete still write on the calling thread, nothing is queued (J1)")
	void writesAreSynchronousWhileEnabled() {
		try (BukkitStatics bukkit = BukkitStatics.install()) {
			List<Runnable>      queued = new ArrayList<>();
			TempBlockRepository live   = liveRepository(bukkit, queued, backend);
			TempBlockRow        first  = row(1L, 1L, "world", 1, 64, 1, "minecraft:stone");

			live.save(first);
			assertEquals(1, live.loadAll().size(), "the row is in the table before save returns");

			live.delete(first);
			assertTrue(live.loadAll().isEmpty(), "the row is gone before delete returns");
			assertTrue(queued.isEmpty(), "no async write may be queued: it could land after a later delete");
		}
	}

	@Test
	@DisplayName("C-62: the autosave takes the normal path, snapshot on the main thread, upsert queued async")
	void autosaveGoesThroughTheNormalAsyncPath() {
		try (BukkitStatics bukkit = BukkitStatics.install()) {
			List<Runnable>      queued = new ArrayList<>();
			AtomicInteger       done   = new AtomicInteger();
			TempBlockRepository live   = liveRepository(bukkit, queued, backend);
			TempBlockRow        gone   =row(1L, 1L, "world", 1, 64, 1, "minecraft:stone");
			TempBlockRow        kept   = row(2L, 1L, "world", 2, 64, 1, "minecraft:dirt");
			live.setDataSupplier(() -> List.of(kept));

			live.save(gone);
			live.delete(gone);
			live.saveAllFromMemory(done::incrementAndGet);   // the production autosave: RepositoryRegistry.saveAll -> saveAllFromMemory(countDown)

			assertEquals(1, queued.size(), "C-62: the whole-table upsert is queued async, never run on the main thread");
			assertTrue(live.loadAll().isEmpty(), "the autosave writes nothing on the main thread");
			assertEquals(0, done.get(), "the countdown waits for the async write");
			queued.get(0).run();

			Collection<TempBlockRow> loaded = live.loadAll();
			assertEquals(1, loaded.size());
			assertEquals(2L, loaded.iterator().next().id());
			assertEquals(1, done.get(), "the countdown callback ran once, after the write");
		}
	}

	@Test
	@DisplayName("C-62: an autosave started off the main thread snapshots on the main thread, then writes async")
	void autosaveOffMainThreadSnapshotsOnMainThenWritesAsync() {
		try (BukkitStatics bukkit = BukkitStatics.install()) {
			List<Runnable>      mainQueue = new ArrayList<>();
			List<Runnable>      asyncQueue = new ArrayList<>();
			AtomicInteger       done      = new AtomicInteger();
			TempBlockRepository live      = liveRepository(bukkit, asyncQueue, backend);
			TempBlockRow        row       = row(1L, 1L, "world", 1, 64, 1, "minecraft:stone");
			live.setDataSupplier(() -> List.of(row));
			doAnswer(invocation -> {
				mainQueue.add(invocation.getArgument(1, Runnable.class));
				return mock(BukkitTask.class);
			}).when(bukkit.scheduler()).runTask(any(Plugin.class), any(Runnable.class));
			bukkit.statics().when(Bukkit::isPrimaryThread).thenReturn(false);

			live.saveAllFromMemory(done::incrementAndGet);   // the production autosave overload

			assertEquals(1, mainQueue.size(), "the snapshot of the rows is taken on the main thread");
			assertTrue(live.loadAll().isEmpty(), "nothing is written from the foreign thread");
			assertEquals(0, done.get(), "the countdown waits for the write");

			bukkit.statics().when(Bukkit::isPrimaryThread).thenReturn(true);
			mainQueue.get(0).run();

			assertEquals(1, asyncQueue.size(), "C-62: the snapshot is taken on the main thread, the upsert queued async");
			assertTrue(live.loadAll().isEmpty(), "the main thread does not write the table");
			asyncQueue.get(0).run();
			assertEquals(1, live.loadAll().size());
			assertEquals(1, done.get(), "the countdown callback ran once, after the write");
		}
	}

	@Test
	@DisplayName("a failing save or delete throws IllegalStateException so the engine can leave the block alone; a failed async autosave only logs")
	void saveFailureThrows() throws SQLException {
		brokenBackend = new SqliteBackend();
		brokenBackend.connect(SqliteDbs.file(tempDir.resolve("no_schema.db")));   // connected, but no cop_temp_block table
		try (BukkitStatics bukkit = BukkitStatics.install()) {
			List<Runnable>      queued = new ArrayList<>();
			TempBlockRepository live   = liveRepository(bukkit, queued, brokenBackend);
			TempBlockRow        row    = row(1L, 1L, "world", 1, 64, 1, "minecraft:stone");
			AtomicInteger       done   = new AtomicInteger();
			live.setDataSupplier(() -> List.of(row));

			assertThrows(IllegalStateException.class, () -> live.save(row));
			assertThrows(IllegalStateException.class, () -> live.delete(row));
			assertDoesNotThrow(() -> live.saveAllFromMemory(done::incrementAndGet),
			                   "the autosave of other repositories must go on");
			assertEquals(1, queued.size(), "C-62: the autosave takes the normal async path");
			assertDoesNotThrow(() -> queued.get(0).run(), "a failed async upsert only logs");
			assertEquals(1, done.get(), "the registry counts down even on failure");
		}
	}

	@Test
	@DisplayName("C-63: saveSet writes every row in one synchronous transaction, nothing is queued")
	void saveSetIsOneSyncWrite() {
		try (BukkitStatics bukkit = BukkitStatics.install()) {
			List<Runnable>      queued = new ArrayList<>();
			TempBlockRepository live   = liveRepository(bukkit, queued, backend);

			live.saveSet(List.of(row(1L, 1L, "world", 1, 64, 1, "minecraft:stone"),
			                     row(2L, 1L, "world", 2, 64, 1, "minecraft:stone"),
			                     row(3L, 1L, "world", 3, 64, 1, "minecraft:stone")));

			assertTrue(queued.isEmpty(), "no async write queued");
			assertEquals(3, live.loadAll().size(), "all rows are in the table before saveSet returns");
		}
	}

	@Test
	@DisplayName("C-63: deleteRows removes exactly those rows by id in one synchronous pass")
	void deleteRowsIsOneSyncWrite() {
		try (BukkitStatics bukkit = BukkitStatics.install()) {
			List<Runnable>      queued = new ArrayList<>();
			TempBlockRepository live   = liveRepository(bukkit, queued, backend);
			TempBlockRow        one    = row(1L, 1L, "world", 1, 64, 1, "minecraft:stone");
			TempBlockRow        two    = row(2L, 1L, "world", 2, 64, 1, "minecraft:stone");
			TempBlockRow        three  = row(3L, 1L, "world", 3, 64, 1, "minecraft:stone");
			live.saveSet(List.of(one, two, three));

			live.deleteRows(List.of(one, two));

			assertTrue(queued.isEmpty(), "no async write queued");
			Collection<TempBlockRow> loaded = live.loadAll();
			assertEquals(1, loaded.size());
			assertEquals(3L, loaded.iterator().next().id());
		}
	}

	@Test
	@DisplayName("C-63 + T-1004: deleteRows still guards a queued async autosave that holds the deleted rows")
	void deleteRowsGuardsTheQueuedAutosave() {
		try (BukkitStatics bukkit = BukkitStatics.install()) {
			List<Runnable>      queued = new ArrayList<>();
			TempBlockRepository live   = liveRepository(bukkit, queued, backend);
			TempBlockRow        row    = row(1L, 1L, "world", 1, 64, 1, "minecraft:stone");
			live.saveSet(List.of(row));
			live.setDataSupplier(() -> List.of(row));

			live.saveAllFromMemory(null);
			live.deleteRows(List.of(row));
			queued.get(0).run();

			assertTrue(live.loadAll().isEmpty(), "the restored row must stay deleted");
		}
	}

	@Test
	@DisplayName("T-1004: a row restored (deleted) while its async autosave is still queued is not brought back by that write")
	void asyncAutosaveDoesNotResurrectARestoredRow() {
		try (BukkitStatics bukkit = BukkitStatics.install()) {
			List<Runnable>      queued = new ArrayList<>();
			TempBlockRepository live   = liveRepository(bukkit, queued, backend);
			TempBlockRow        row    = row(1L, 1L, "world", 1, 64, 1, "minecraft:stone");
			live.save(row);
			live.setDataSupplier(() -> List.of(row));

			live.saveAllFromMemory(null);   // the snapshot still holds the row
			live.delete(row);               // the restore deletes it before the async upsert runs
			assertEquals(1, queued.size());
			queued.get(0).run();            // the late upsert lands

			assertTrue(live.loadAll().isEmpty(), "the restored row must stay deleted");
		}
	}
}

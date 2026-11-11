package org.luckyraven.gangland.copsncrooks.database;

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
import org.luckyraven.keystone.testkit.DbFiles;
import org.luckyraven.keystone.testkit.PluginMocks;
import org.luckyraven.keystone.testkit.SqliteDbs;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Collection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/** Lane tempblocks, P-TB-6: the snapshot rows survive in a real SQLite table, original block data included. */
@DisplayName("TempBlockRepository: real SQLite through the DatabaseBackend SPI")
class TempBlockRepositoryTest {

	private static final String STAIRS = "minecraft:oak_stairs[facing=east,half=top,shape=straight,waterlogged=false]";

	@TempDir(cleanup = CleanupMode.NEVER)   // Windows: Hikari/SQLite holds the .db handle past the test
	Path tempDir;

	private SqliteBackend       backend;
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
}

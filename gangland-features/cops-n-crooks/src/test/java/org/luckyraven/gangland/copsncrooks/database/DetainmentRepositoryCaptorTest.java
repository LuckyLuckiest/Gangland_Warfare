package org.luckyraven.gangland.copsncrooks.database;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentState;
import org.luckyraven.keystone.persistence.database.DatabaseHandler;
import org.luckyraven.keystone.persistence.database.backend.DatabaseBackend;
import org.luckyraven.keystone.persistence.database.backend.SqliteBackend;
import org.luckyraven.keystone.persistence.database.schema.TableSchemas;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.testkit.DbFiles;
import org.luckyraven.keystone.testkit.PluginMocks;
import org.luckyraven.keystone.testkit.SqliteDbs;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

/**
 * 0.22.0 licence lane: {@code detainment.captor_id}, the licensed hunter who captured the row's player. The column is
 * nullable TEXT appended LAST; a row written before it (8 or 9 columns) loads with a null captor.
 */
@DisplayName("DetainmentRepository - captor_id (0.22.0 licence)")
class DetainmentRepositoryCaptorTest {

	private static final UUID ALICE  = UUID.fromString("00000000-0000-0000-0000-00000000a11c");
	private static final UUID BOB    = UUID.fromString("00000000-0000-0000-0000-00000000b0b0");
	private static final UUID HUNTER = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

	@TempDir(cleanup = CleanupMode.NEVER)   // Windows: Hikari/SQLite holds the .db handle past the test
	Path tempDir;

	private Path                 dbFile;
	private SqliteBackend        backend;
	private DetainmentRepository repository;

	@BeforeEach
	void setUp() throws SQLException {
		dbFile  = tempDir.resolve("detainment-captor.db");
		backend = new SqliteBackend();
		backend.connect(SqliteDbs.file(dbFile));
		backend.applySchema(TableSchemas.fromTable(new JailTable()));
		backend.applySchema(TableSchemas.fromTable(new DetainmentTable(new JailTable())));

		JavaPlugin plugin = PluginMocks.plugin(tempDir);
		repository = new DetainmentRepository(plugin, mock(DatabaseHandler.class), backend);
	}

	@AfterEach
	void tearDown() {
		backend.disconnect();
		DbFiles.release(tempDir);
	}

	@Test
	@DisplayName("captor_id is the LAST column of the table and holds text")
	void captorIsTheLastColumn() throws SQLException {
		List<String> columns = new ArrayList<>();
		try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbFile.toAbsolutePath());
		     Statement stmt = conn.createStatement();
		     ResultSet rs = stmt.executeQuery("PRAGMA table_info('detainment')")) {
			while (rs.next()) columns.add(rs.getString("name"));
		}

		assertEquals("captor_id", columns.get(columns.size() - 1), "columns: " + columns);
		assertEquals("origin_type", columns.get(columns.size() - 2), "origin_type keeps its place");
	}

	@Test
	@DisplayName("a captor survives the save/load round trip next to the origin; a row with none loads null")
	void roundTrip() {
		DetainedPlayer captured = new DetainedPlayer(ALICE, null, DetainmentState.HANDCUFFED);
		captured.setOrigin(ArrestOrigin.DEAD_OR_ALIVE);
		captured.setCaptor(HUNTER);
		DetainedPlayer plain = new DetainedPlayer(BOB, null, DetainmentState.HANDCUFFED);
		plain.setOrigin(ArrestOrigin.CUFFED);
		repository.saveAll(List.of(captured, plain));

		List<DetainedPlayer> loaded = List.copyOf(repository.loadAll());

		DetainedPlayer alice = loaded.stream().filter(row -> ALICE.equals(row.getPlayerId())).findFirst().orElseThrow();
		DetainedPlayer bob   = loaded.stream().filter(row -> BOB.equals(row.getPlayerId())).findFirst().orElseThrow();
		assertEquals(HUNTER, alice.getCaptor());
		assertEquals(ArrestOrigin.DEAD_OR_ALIVE, alice.getOrigin());
		assertNull(bob.getCaptor());
		assertEquals(ArrestOrigin.CUFFED, bob.getOrigin());
	}

	@Test
	@DisplayName("clearing the captor and saving again clears the column")
	void clearedCaptorIsSavedNull() {
		DetainedPlayer row = new DetainedPlayer(ALICE, null, DetainmentState.HANDCUFFED);
		row.setCaptor(HUNTER);
		repository.save(row);
		assertEquals(HUNTER, repository.loadAll().iterator().next().getCaptor());

		row.setCaptor(null);
		repository.save(row);

		assertNull(repository.loadAll().iterator().next().getCaptor());
	}

	/** The load tolerates rows shorter than the table (a legacy select) and a captor that is not a uuid. */
	@Test
	@DisplayName("legacy rows of 8 or 9 columns load with a null captor; a garbage captor reads null; a good one is read")
	void legacyRowsLoadWithNullCaptor() throws SQLException {
		BukkitStatics bukkit = BukkitStatics.install();
		try {
			DatabaseBackend mocked = mock(DatabaseBackend.class);
			DetainmentRepository legacy = new DetainmentRepository(mock(JavaPlugin.class), mock(DatabaseHandler.class),
			                                                       mocked);
			Object[] eight = {ALICE.toString(), 1L, "JAILED", null, 5000L, 3L, 700.0, 0L};
			Object[] nine  = {BOB.toString(), 1L, "JAILED", null, 5000L, 3L, 700.0, 0L, "SURRENDERED"};
			Object[] ten   = {HUNTER.toString(), 1L, "JAILED", null, 5000L, 3L, 700.0, 0L, "DEAD_OR_ALIVE",
			                  ALICE.toString()};
			Object[] junk  = {UUID.randomUUID().toString(), 1L, "JAILED", null, 5000L, 3L, 700.0, 0L, "DEAD_OR_ALIVE",
			                  "not-a-uuid"};
			doReturn(Arrays.asList(eight, nine, ten, junk)).when(mocked).query(anyString(), any());

			List<DetainedPlayer> loaded = List.copyOf(legacy.doLoadAll());

			assertEquals(4, loaded.size(), "no row is skipped for a missing or bad captor");
			assertNull(loaded.get(0).getCaptor());
			assertNull(loaded.get(1).getCaptor());
			assertEquals(ArrestOrigin.SURRENDERED, loaded.get(1).getOrigin(), "the origin is still read at its place");
			assertEquals(ALICE, loaded.get(2).getCaptor());
			assertEquals(ArrestOrigin.DEAD_OR_ALIVE, loaded.get(2).getOrigin());
			assertNull(loaded.get(3).getCaptor());
		} finally {
			bukkit.close();
		}
	}
}

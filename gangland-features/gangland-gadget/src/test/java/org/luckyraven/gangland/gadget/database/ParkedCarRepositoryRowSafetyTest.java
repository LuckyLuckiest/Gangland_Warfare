package org.luckyraven.gangland.gadget.database;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.gadget.car.ParkedCar;
import org.luckyraven.keystone.persistence.database.DatabaseHandler;
import org.luckyraven.keystone.persistence.database.backend.DatabaseBackend;
import org.luckyraven.keystone.persistence.database.backend.SqliteBackend;
import org.luckyraven.keystone.persistence.database.schema.TableSchemas;
import org.luckyraven.keystone.testkit.DbFiles;
import org.luckyraven.keystone.testkit.PluginMocks;
import org.luckyraven.keystone.testkit.SqliteDbs;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collection;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

/**
 * T-199 (gadget half): numeric parked-car columns may arrive as Long, BigDecimal or NULL. The hard casts threw and
 * failed the whole load; each numeric column now reads through {@code Number}, a NULL reads as zero.
 */
@DisplayName("ParkedCarRepository row safety - numeric columns read through Number (T-199)")
class ParkedCarRepositoryRowSafetyTest {

	private DatabaseBackend     backend;
	private ParkedCarRepository repository;

	@BeforeEach
	void setUp() {
		backend    = mock(DatabaseBackend.class);
		repository = new ParkedCarRepository(mock(JavaPlugin.class), mock(DatabaseHandler.class), backend);
	}

	private void rows(Object[]... rows) throws SQLException {
		doReturn(Arrays.asList(rows)).when(backend).query(anyString(), any());
	}

	@Test
	@DisplayName("Long, BigDecimal and Integer numeric columns load with their values")
	void widerNumericTypes_load() throws SQLException {
		rows(new Object[] {
				"car-db-1", "sedan", "world", new BigDecimal("1.5"), 2.0d, 3L, new BigDecimal("90"), 50L, 100,
				10L, null, null
		});

		Collection<ParkedCar> loaded = repository.doLoadAll();

		assertEquals(1, loaded.size());
		ParkedCar car = loaded.iterator().next();
		assertEquals(50, car.getFuel());
		assertEquals(100, car.getMaxFuel());
		assertEquals(10, car.getDurability());
	}

	@Test
	@DisplayName("NULL numeric columns read as zero instead of throwing")
	void nullNumerics_readAsZero() throws SQLException {
		rows(new Object[] {
				"car-db-2", "sedan", "world", null, null, null, null, null, null, null, null, null
		});

		Collection<ParkedCar> loaded = repository.doLoadAll();

		assertEquals(1, loaded.size());
		ParkedCar car = loaded.iterator().next();
		assertEquals(0, car.getFuel());
		assertEquals(0, car.getDurability());
	}

	// ---- Task 13: hidden_parts ----

	@TempDir(cleanup = CleanupMode.NEVER)   // Windows: SQLite holds the .db handle past the test
	Path tempDir;

	private static ParkedCar record(String dbId, String... parts) {
		ParkedCar car = new ParkedCar(dbId, "sports_car", "world", 1, 2, 3, 90f, 0, 0, 500, null, null);
		car.setHiddenParts(List.of(parts));
		return car;
	}

	@Test
	@DisplayName("hiddenParts: NULL, an empty string and a row from before the column read as an empty set")
	void hiddenParts_absentReadsEmpty() throws SQLException {
		rows(new Object[] {"a", "sedan", "world", 1.0, 2.0, 3.0, 90.0, 0, 0, 1, null, null, 1.0, null},
		     new Object[] {"b", "sedan", "world", 1.0, 2.0, 3.0, 90.0, 0, 0, 1, null, null, 1.0, ""},
		     new Object[] {"c", "sedan", "world", 1.0, 2.0, 3.0, 90.0, 0, 0, 1, null, null, 1.0});

		for (ParkedCar car : repository.doLoadAll()) {
			assertTrue(car.getHiddenParts().isEmpty(), car.getDbId());
		}
	}

	@Test
	@DisplayName("hiddenParts: empty names are skipped")
	void hiddenParts_skipsEmptyNames() throws SQLException {
		rows(new Object[] {"a", "sedan", "world", 1.0, 2.0, 3.0, 90.0, 0, 0, 1, null, null, 0.5,
		                   ",Front_Tyre_Left,,Rear_Tyre_Right,"});

		assertEquals(List.of("Front_Tyre_Left", "Rear_Tyre_Right"),
		             List.copyOf(repository.doLoadAll().iterator().next().getHiddenParts()));
	}

	@Test
	@DisplayName("hiddenParts: the table writes the names sorted and joined, NULL for an empty set")
	void hiddenParts_columnValue() {
		ParkedCarTable table = new ParkedCarTable();

		assertTrue(table.getAttributes().get("hidden_parts").isCanBeNull());
		assertEquals("Front_Tyre_Left,Rear_Tyre_Right",
		             table.getData(record("a", "Rear_Tyre_Right", "Front_Tyre_Left"))[13]);
		assertNull(table.getData(record("b"))[13]);
	}

	private SqliteBackend realBackend() throws SQLException {
		SqliteBackend sqlite = new SqliteBackend();
		sqlite.connect(SqliteDbs.file(tempDir.resolve("parked.db")));
		sqlite.applySchema(TableSchemas.fromTable(new ParkedCarTable()));
		return sqlite;
	}

	@Test
	@DisplayName("hiddenParts: two names round-trip through a real database in sorted order; empty stays empty")
	void hiddenParts_roundTrip() throws SQLException {
		SqliteBackend sqlite = realBackend();
		try {
			ParkedCarRepository real = new ParkedCarRepository(PluginMocks.plugin(tempDir),
			                                                   mock(DatabaseHandler.class), sqlite);
			real.save(record("two", "Rear_Tyre_Right", "Front_Tyre_Left"));
			real.save(record("none"));

			for (ParkedCar car : real.loadAll()) {
				if (car.getDbId().equals("two")) {
					assertEquals(List.of("Front_Tyre_Left", "Rear_Tyre_Right"), List.copyOf(car.getHiddenParts()));
				} else {
					assertTrue(car.getHiddenParts().isEmpty());
				}
			}
			assertEquals(2, real.loadAll().size());
		} finally {
			sqlite.disconnect();
			DbFiles.release(tempDir);
		}
	}

	@Test
	@DisplayName("hiddenParts: a database created without the column gets it on the next start and keeps its rows")
	void hiddenParts_addedToAnOldDatabase() throws SQLException {
		String url = "jdbc:sqlite:" + tempDir.resolve("parked.db").toAbsolutePath();
		try (Connection old = DriverManager.getConnection(url); Statement stmt = old.createStatement()) {
			stmt.execute("CREATE TABLE parked_car (id VARCHAR(255) NOT NULL, car_id VARCHAR(255) NOT NULL, "
			             + "world VARCHAR(255) NOT NULL, x DOUBLE NOT NULL DEFAULT 0, y DOUBLE NOT NULL DEFAULT 0, "
			             + "z DOUBLE NOT NULL DEFAULT 0, yaw FLOAT NOT NULL DEFAULT 0, fuel INTEGER NOT NULL DEFAULT 0, "
			             + "max_fuel INTEGER NOT NULL DEFAULT 0, durability INTEGER NOT NULL DEFAULT 0, "
			             + "placer_uuid VARCHAR(255), exhaust_side VARCHAR(255), tyre_multiplier DOUBLE DEFAULT 1.0, "
			             + "PRIMARY KEY (id))");
			stmt.execute("INSERT INTO parked_car VALUES ('old', 'sports_car', 'world', 1, 2, 3, 90, 0, 0, 500, NULL, "
			             + "NULL, 0.5)");
		}

		SqliteBackend sqlite = realBackend();
		try {
			ParkedCarRepository real = new ParkedCarRepository(PluginMocks.plugin(tempDir),
			                                                   mock(DatabaseHandler.class), sqlite);
			Collection<ParkedCar> loaded = real.loadAll();

			assertEquals(1, loaded.size());
			ParkedCar car = loaded.iterator().next();
			assertEquals(0.5, car.getTyreMultiplier(), 1e-9);
			assertTrue(car.getHiddenParts().isEmpty());

			car.setHiddenParts(Set.of("Front_Tyre_Left"));
			real.save(car);
			assertEquals(Set.of("Front_Tyre_Left"), real.loadAll().iterator().next().getHiddenParts());
		} finally {
			sqlite.disconnect();
			DbFiles.release(tempDir);
		}
	}
}

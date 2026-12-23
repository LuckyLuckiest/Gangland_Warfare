package org.luckyraven.gangland.gadget.database;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.gadget.car.ExhaustSide;
import org.luckyraven.gangland.gadget.car.ParkedCar;
import org.luckyraven.keystone.persistence.database.DatabaseHandler;
import org.luckyraven.keystone.persistence.database.backend.DatabaseBackend;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collection;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

/**
 * P-SPIKE-2 (restart half): a normal shutdown despawns every parked minecart and respawns it from its database row,
 * so the flat-tyre multiplier must ride in the {@code parked_car} row (column {@code tyre_multiplier}) or a restart
 * would fit new tyres.
 */
@DisplayName("ParkedCar tyre_multiplier column - round trip and legacy rows")
class ParkedCarTyreColumnTest {

	private static final UUID PLACER = UUID.randomUUID();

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

	private ParkedCar car(double tyre) {
		ParkedCar car = new ParkedCar("db-1", "sedan", "world", 1, 2, 3, 90f, 40, 100, 450, PLACER, ExhaustSide.LEFT);
		car.setTyreMultiplier(tyre);
		return car;
	}

	@Test
	@DisplayName("tableDeclaresTyreColumn: the schema has a tyre_multiplier attribute")
	void tableDeclaresTyreColumn() {
		ParkedCarTable table = new ParkedCarTable();

		assertTrue(table.getAttributes().containsKey("tyre_multiplier"));
		// ALTER ... ADD COLUMN on a deployed database: a NOT NULL column needs a default, else the add fails.
		var column = table.getAttributes().get("tyre_multiplier");
		assertTrue(column.isCanBeNull() || Double.valueOf(1.0).equals(column.getDefaultValue()),
		           "tyre_multiplier must be nullable or default to 1.0 so deployed databases can add it");
	}

	@Test
	@DisplayName("getDataWritesTyreMultiplierLast: a 13th value after exhaust_side")
	void getDataWritesTyreMultiplierLast() {
		Object[] row = new ParkedCarTable().getData(car(0.5));

		assertEquals(16, row.length);
		assertEquals(0.5, (Double) row[12], 1e-9);
	}

	@Test
	@DisplayName("freshTyresRoundTripAsOne: a record that never got spiked writes 1.0")
	void freshTyresRoundTripAsOne() {
		Object[] row = new ParkedCarTable().getData(car(1.0));

		assertEquals(1.0, (Double) row[12], 1e-9);
	}

	@Test
	@DisplayName("loadReadsTyreMultiplier: a 13-column row loads its multiplier (Number of any width)")
	void loadReadsTyreMultiplier() throws SQLException {
		rows(new Object[] {"db-1", "sedan", "world", 1.0, 2.0, 3.0, 90.0, 40, 100, 450, PLACER.toString(), "LEFT",
		                   new java.math.BigDecimal("0.5")});

		Collection<ParkedCar> loaded = repository.doLoadAll();

		assertEquals(0.5, loaded.iterator().next().getTyreMultiplier(), 1e-9);
	}

	@Test
	@DisplayName("zeroIsFlat: a car a strip with Speed_Multiplier 0 stopped is still flat after a restart")
	void zeroIsFlat() throws SQLException {
		rows(new ParkedCarTable().getData(car(0.0)));

		assertEquals(0.0, repository.doLoadAll().iterator().next().getTyreMultiplier(), 1e-9);
	}

	@Test
	@DisplayName("legacyRowMeansFreshTyres: a 12-column row (pre-0.22) loads with multiplier 1.0")
	void legacyRowMeansFreshTyres() throws SQLException {
		rows(new Object[] {"db-1", "sedan", "world", 1.0, 2.0, 3.0, 90.0, 40, 100, 450, null, null});

		Collection<ParkedCar> loaded = repository.doLoadAll();

		assertEquals(1.0, loaded.iterator().next().getTyreMultiplier(), 1e-9);
	}

	@Test
	@DisplayName("nullColumnMeansFreshTyres: NULL in the new column (migrated row) loads as 1.0")
	void nullColumnMeansFreshTyres() throws SQLException {
		rows(new Object[] {"db-1", "sedan", "world", 1.0, 2.0, 3.0, 90.0, 40, 100, 450, null, null, null});

		Collection<ParkedCar> loaded = repository.doLoadAll();

		assertEquals(1.0, loaded.iterator().next().getTyreMultiplier(), 1e-9);
	}
}

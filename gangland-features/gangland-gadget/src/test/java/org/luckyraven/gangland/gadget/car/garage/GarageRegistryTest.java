package org.luckyraven.gangland.gadget.car.garage;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.gadget.database.GarageRepository;
import org.luckyraven.gangland.gadget.database.GarageTable;
import org.luckyraven.keystone.persistence.database.DatabaseHandler;
import org.luckyraven.keystone.persistence.database.backend.SqliteBackend;
import org.luckyraven.keystone.persistence.database.schema.TableSchemas;
import org.luckyraven.keystone.testkit.DbFiles;
import org.luckyraven.keystone.testkit.PluginMocks;
import org.luckyraven.keystone.testkit.SqliteDbs;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Garages G3: the garage rows over a real SQLite file, and which garage a location is in. */
@DisplayName("GarageRegistry - rows, names and the area")
class GarageRegistryTest {

	@TempDir(cleanup = CleanupMode.NEVER)   // Windows: Hikari/SQLite holds the .db handle past the test
	Path tempDir;

	private final World world  = world("world");
	private final World nether = world("nether");

	private SqliteBackend    backend;
	private GarageRepository repository;
	private GarageRegistry   garages;

	private static World world(String name) {
		World world = mock(World.class);
		when(world.getName()).thenReturn(name);
		return world;
	}

	@BeforeEach
	void setUp() throws SQLException {
		backend = new SqliteBackend();
		backend.connect(SqliteDbs.file(tempDir.resolve("garage.db")));
		backend.applySchema(TableSchemas.fromTable(new GarageTable()));

		repository = new GarageRepository(PluginMocks.plugin(tempDir), mock(DatabaseHandler.class), backend);
		garages    = new GarageRegistry(repository);
	}

	@AfterEach
	void tearDown() {
		backend.disconnect();
		DbFiles.release(tempDir);
	}

	private Location at(double x, double y, double z) {
		return new Location(world, x, y, z);
	}

	/** The registry a server has after a restart. */
	private GarageRegistry restarted() {
		GarageRegistry next = new GarageRegistry(repository);
		next.onInitialize(true);
		return next;
	}

	@Test
	@DisplayName("two corners on one floor hold what stands on it: one block below to four blocks above")
	void headroom() {
		Garage garage = garages.create("Downtown", at(10.5, 64, 10.5), at(4.2, 66, -3.7));

		assertEquals(4, garage.box().minX());
		assertEquals(63, garage.box().minY());
		assertEquals(-4, garage.box().minZ());
		assertEquals(10, garage.box().maxX());
		assertEquals(70, garage.box().maxY());
		assertEquals(10, garage.box().maxZ());
	}

	@Test
	@DisplayName("a location is in the garage whose box and world hold it")
	void at() {
		Garage downtown = garages.create("Downtown", at(0, 64, 0), at(5, 64, 5));
		Garage docks    = garages.create("Docks", at(20, 64, 0), at(25, 64, 5));

		assertEquals(downtown, garages.at(at(5.9, 68.9, 0)));
		assertEquals(docks, garages.at(at(20, 63, 2)));
		assertNull(garages.at(at(6, 64, 0)));
		assertNull(garages.at(at(0, 69, 0)));
		assertNull(garages.at(new Location(nether, 1, 64, 1)));
		assertNull(garages.at(new Location(null, 1, 64, 1)));
	}

	@Test
	@DisplayName("a name is found whatever its case")
	void names() {
		Garage garage = garages.create("Downtown", at(0, 64, 0), at(5, 64, 5));

		assertEquals(garage, garages.get("dOWNTOWN"));
		assertNull(garages.get("uptown"));
	}

	@Test
	@DisplayName("a garage without a mechanic, his spot, and a move of it are all there after a restart")
	void survivesARestart() {
		garages.create("Docks", at(20, 64, 0), at(25, 64, 5));
		Garage downtown = garages.create("Downtown", at(0, 64, 0), at(5, 64, 5));
		assertEquals(garages.all(), restarted().all());
		assertNull(restarted().get("Docks").mechanic());

		garages.placeMechanic(downtown, new Location(world, 1.5, 64, 1.5, 90f, 30f));
		garages.placeMechanic(downtown, new Location(world, 2.25, 64.5, 3.75, -45.5f, 0f));

		Garage loaded = restarted().get("downtown");
		assertEquals(new Garage.Spot(2.25, 64.5, 3.75, -45.5f), loaded.mechanic());
		assertEquals(garages.get(downtown.id()), loaded);
	}

	@Test
	@DisplayName("a removed garage is gone, also after a restart, and the ids of the others stay")
	void remove() {
		Garage docks    = garages.create("Docks", at(20, 64, 0), at(25, 64, 5));
		Garage downtown = garages.create("Downtown", at(0, 64, 0), at(5, 64, 5));

		garages.remove(docks);

		assertNull(garages.get("Docks"));
		assertEquals(List.of(downtown), restarted().all());
	}

	@Test
	@DisplayName("a reload reads the same garages again")
	void reload() {
		Garage garage = garages.create("Downtown", at(0, 64, 0), at(5, 64, 5));

		garages.onPreClear();
		garages.onClear();
		garages.onInitialize(false);

		assertEquals(List.of(garage), garages.all());
	}

	@Test
	@DisplayName("contains asks the garage itself, for a car or a player")
	void contains() {
		Garage garage = garages.create("Downtown", at(0, 64, 0), at(5, 64, 5));

		assertTrue(garage.contains(at(3, 65, 3)));
		assertFalse(garage.contains(at(3, 65, 6)));
	}

}

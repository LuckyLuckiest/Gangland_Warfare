package org.luckyraven.gangland.data.teleportation;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.database.GanglandDatabase;
import org.luckyraven.gangland.database.repositories.waypoint.WaypointRepository;
import org.luckyraven.keystone.permission.PermissionManager;
import org.luckyraven.keystone.persistence.repository.RepositoryRegistry;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

/**
 * R35: a row of a type this version does not know is skipped at load but stays in the table. Its id must never be handed
 * to a new waypoint. The renumbering after a delete is covered by {@link WaypointDeleteOrderTest}.
 */
@DisplayName("WaypointManager - ids of rows skipped at load")
class WaypointManagerIdsTest {

	private BukkitStatics    bukkit;
	private GanglandDatabase database;
	private WaypointManager  manager;

	@BeforeEach
	void setUp() {
		bukkit   = BukkitStatics.install();
		database = mock(GanglandDatabase.class);
		manager  = new WaypointManager(database, mock(PermissionManager.class));
	}

	@AfterEach
	void tearDown() {
		Waypoint.setID(0);
		bukkit.close();
	}

	private static Waypoint waypoint(String name, int id) {
		Waypoint waypoint = new Waypoint(name, "gangland");
		waypoint.setUsedId(id);
		waypoint.setType(Waypoint.WaypointType.SPAWN);
		waypoint.setCoordinates("world", 1, 2, 3, 0F, 0F);
		return waypoint;
	}

	@Test
	@DisplayName("initialize floors the next id on the highest stored row, a skipped one included")
	void initialize_floorsTheNextIdOnTheHighestStoredRow() {
		WaypointRepository repository = mock(WaypointRepository.class);
		RepositoryRegistry registry   = mock(RepositoryRegistry.class);
		when(database.getRepositoryRegistry()).thenReturn(registry);
		when(registry.getRepository(Waypoint.class)).thenReturn(repository);
		when(repository.loadAll()).thenReturn(List.of(waypoint("kept", 2)));
		when(repository.getHighestStoredId()).thenReturn(5);

		manager.initialize();

		assertEquals(6, new Waypoint("new", "gangland").getUsedId());
	}
}

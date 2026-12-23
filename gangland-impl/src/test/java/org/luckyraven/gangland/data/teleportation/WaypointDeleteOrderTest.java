package org.luckyraven.gangland.data.teleportation;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.database.GanglandDatabase;
import org.luckyraven.gangland.database.repositories.waypoint.WaypointRepository;
import org.luckyraven.gangland.database.tables.waypoint.WaypointTable;
import org.luckyraven.keystone.permission.PermissionManager;
import org.luckyraven.keystone.persistence.database.DatabaseHandler;
import org.luckyraven.keystone.persistence.database.backend.SqliteBackend;
import org.luckyraven.keystone.persistence.database.schema.TableSchemas;
import org.luckyraven.keystone.persistence.repository.RepositoryRegistry;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.testkit.DbFiles;
import org.luckyraven.keystone.testkit.PluginMocks;
import org.luckyraven.keystone.testkit.SqliteDbs;
import org.mockito.InOrder;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T-1288: a waypoint delete and the renumbering behind it are writes of the waypoint repository, so they run in order
 * with an autosave that already copied the old rows. The async tasks are run newest first, the order that used to
 * bring the waypoint back.
 */
class WaypointDeleteOrderTest {

	@TempDir(cleanup = CleanupMode.NEVER)   // Windows: SQLite holds the .db handle past the test
	Path tempDir;

	private final List<Runnable> asyncTasks = new ArrayList<>();

	private BukkitStatics      bukkit;
	private SqliteBackend      backend;
	private WaypointRepository repository;
	private WaypointManager    manager;
	private Path               db;

	@BeforeEach
	void setUp() throws SQLException {
		bukkit = BukkitStatics.install();
		bukkit.statics().when(Bukkit::isPrimaryThread).thenReturn(true);
		when(bukkit.scheduler().runTaskAsynchronously(any(Plugin.class), any(Runnable.class))).thenAnswer(call -> {
			asyncTasks.add(call.getArgument(1));
			return null;
		});

		db      = tempDir.resolve("waypoint.db");
		backend = new SqliteBackend();
		backend.connect(SqliteDbs.file(db));
		backend.applySchema(TableSchemas.fromTable(new WaypointTable()));

		JavaPlugin plugin = PluginMocks.enabledPlugin(tempDir);
		repository = new WaypointRepository(plugin, mock(DatabaseHandler.class), backend);

		GanglandDatabase   database = mock(GanglandDatabase.class);
		RepositoryRegistry registry = mock(RepositoryRegistry.class);
		when(database.getRepositoryRegistry()).thenReturn(registry);
		when(registry.getRepository(Waypoint.class)).thenReturn(repository);
		manager = new WaypointManager(database, mock(PermissionManager.class));
	}

	@AfterEach
	void tearDown() {
		Waypoint.setID(0);
		backend.disconnect();
		DbFiles.release(tempDir);
		bukkit.close();
	}

	private void store(String name, int id) {
		Waypoint waypoint = new Waypoint(name, "gangland");
		waypoint.setUsedId(id);
		waypoint.setCoordinates("world", id, 2, 3, 0F, 0F);
		repository.save(waypoint);
		runTasksNewestFirst();
	}

	private void sql(String statement) throws SQLException {
		try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + db.toAbsolutePath());
		     Statement update = connection.createStatement()) {
			update.executeUpdate(statement);
		}
	}

	private void runTasksNewestFirst() {
		while (!asyncTasks.isEmpty()) asyncTasks.remove(asyncTasks.size() - 1).run();
	}

	private Map<Integer, String> rows() throws SQLException {
		Map<Integer, String> rows = new TreeMap<>();
		try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + db.toAbsolutePath());
		     Statement select = connection.createStatement();
		     ResultSet result = select.executeQuery("SELECT id, name FROM waypoint")) {
			while (result.next()) rows.put(result.getInt(1), result.getString(2));
		}
		return rows;
	}

	@Test
	@DisplayName("T-1288: the last waypoint stays deleted when an autosave copied it before the delete")
	void deleteLast_afterAnAutosaveCopiedIt_staysDeleted() throws SQLException {
		store("a", 1);
		store("b", 2);
		store("c", 3);
		manager.initialize();

		repository.saveAllFromMemory();
		manager.delete(manager.get(3));
		runTasksNewestFirst();

		assertEquals(Map.of(1, "a", 2, "b"), rows());
	}

	@Test
	@DisplayName("T-1288: the rows behind a deleted waypoint are renumbered once, none is left under its old id")
	void deleteFirst_afterAnAutosaveCopiedIt_leavesNoOldRow() throws SQLException {
		store("a", 1);
		store("b", 2);
		store("c", 3);
		manager.initialize();

		repository.saveAllFromMemory();
		manager.delete(manager.get(1));
		runTasksNewestFirst();

		assertEquals(Map.of(1, "b", 2, "c"), rows());
	}

	@Test
	@DisplayName("two deletes before any write ran leave the waypoints that are in memory")
	void twoDeletes_beforeAnyWriteRan() throws SQLException {
		store("a", 1);
		store("b", 2);
		store("c", 3);
		store("d", 4);
		manager.initialize();

		manager.delete(manager.get(2));
		manager.delete(manager.get(1));
		runTasksNewestFirst();

		assertEquals(Map.of(1, "c", 2, "d"), rows());
	}

	@Test
	@DisplayName("the ids in memory are compacted at once, on the calling thread")
	void delete_compactsMemoryBeforeAnyTaskRuns() {
		store("a", 1);
		store("b", 2);
		manager.initialize();
		Waypoint b = manager.get(2);

		manager.delete(manager.get(1));

		assertSame(b, manager.get(1));
		assertEquals(1, manager.size());
	}

	@Test
	@DisplayName("a row of an unknown type keeps its row and id, the rest is renumbered around it (R35)")
	void delete_keepsUnloadedRow_andRenumbersAroundIt() throws SQLException {
		store("gone", 1);
		store("a", 2);
		store("future", 3);
		store("c", 5);
		store("d", 6);
		sql("UPDATE waypoint SET type = 'hospital_v2' WHERE name = 'future'");
		manager.initialize();

		manager.delete(manager.get(1));
		runTasksNewestFirst();

		assertEquals(Map.of(1, "a", 2, "c", 3, "future", 4, "d"), rows());
		assertEquals(5, new Waypoint("new", "gangland").getUsedId());
	}

	@Test
	@DisplayName("the next id stays above the row of an unknown type")
	void delete_nextIdStaysAboveAnUnloadedRow() throws SQLException {
		store("a", 1);
		store("b", 2);
		store("future", 9);
		sql("UPDATE waypoint SET type = 'hospital_v2' WHERE name = 'future'");
		manager.initialize();

		manager.delete(manager.get(1));

		assertEquals(10, new Waypoint("new", "gangland").getUsedId());
	}

	@Test
	@DisplayName("a waypoint created since the last autosave survives a delete, and its id is not handed out again")
	void delete_keepsAnUnsavedWaypoint() throws SQLException {
		store("a", 1);
		store("b", 2);
		manager.initialize();
		Waypoint unsaved = new Waypoint("new", "gangland");
		manager.add(unsaved);

		manager.delete(manager.get(1));
		runTasksNewestFirst();

		assertSame(unsaved, manager.get(unsaved.getUsedId()));
		assertEquals(3, new Waypoint("next", "gangland").getUsedId());
		assertEquals(Map.of(1, "b", 2, "new"), rows());
	}

	@Test
	@DisplayName("T-261: a waypoint read from a row without a numeric id is not renumbered")
	void delete_leavesAWaypointWithoutAnIdAlone() throws SQLException {
		store("a", 1);
		store("b", 2);
		manager.initialize();
		Waypoint noId = new Waypoint("noId", "gangland");
		noId.setUsedId(0);
		manager.add(noId);

		manager.delete(manager.get(1));
		runTasksNewestFirst();

		assertSame(noId, manager.get(0));
		assertEquals(Map.of(1, "b"), rows());
	}

	@Test
	@DisplayName("after a failed load a delete renumbers nothing: the stored rows it does not know stay as they are")
	void delete_afterAFailedLoad_keepsTheStoredRows() throws SQLException {
		store("a", 1);
		store("b", 2);
		manager.initialize();
		failNextLoad();
		Waypoint x = new Waypoint("x", "gangland");
		Waypoint y = new Waypoint("y", "gangland");
		manager.add(x);
		manager.add(y);

		manager.delete(x);
		repository.saveAllFromMemory();
		runTasksNewestFirst();

		assertEquals(Map.of(1, "a", 2, "b", 4, "y"), rows());
		assertEquals(5, new Waypoint("next", "gangland").getUsedId());
	}

	@Test
	@DisplayName("nobody keeps a deleted waypoint selected: it could still be teleported to")
	void delete_clearsTheSelectionOfTheDeletedWaypoint() {
		store("a", 1);
		store("b", 2);
		manager.initialize();
		Player onDeleted = mock(Player.class);
		Player onKept    = mock(Player.class);
		Waypoint kept    = manager.get(2);
		manager.playerSelect(onDeleted, manager.get(1));
		manager.playerSelect(onKept, kept);

		manager.delete(manager.get(1));

		assertNull(manager.getSelected(onDeleted));
		assertSame(kept, manager.getSelected(onKept));
	}

	private void failNextLoad() throws SQLException {
		manager.clear();
		sql("ALTER TABLE waypoint RENAME TO waypoint_away");
		manager.initialize();
		sql("ALTER TABLE waypoint_away RENAME TO waypoint");
		assertEquals(0, manager.size());
	}

	@Test
	@DisplayName("the moved rows are written before the freed ids are deleted, so no kept waypoint is ever without a row")
	void delete_writesTheMovedRowsBeforeItDeletesTheFreedId() {
		Waypoint a = stored("a", 1);
		Waypoint b = stored("b", 2);
		Waypoint d = stored("c", 3);
		WaypointRepository mocked   = mock(WaypointRepository.class);
		GanglandDatabase   database = mock(GanglandDatabase.class);
		RepositoryRegistry registry = mock(RepositoryRegistry.class);
		when(database.getRepositoryRegistry()).thenReturn(registry);
		when(registry.getRepository(Waypoint.class)).thenReturn(mocked);
		when(mocked.loadAll()).thenReturn(List.of(a, b, d));
		when(mocked.isLoaded()).thenReturn(true);
		WaypointManager mockedManager = new WaypointManager(database, mock(PermissionManager.class));
		mockedManager.initialize();

		mockedManager.delete(a);

		InOrder order = inOrder(mocked);
		order.verify(mocked).saveAll(List.of(b, d));
		order.verify(mocked).delete(argThat(row -> row.getUsedId() == 3));
		verify(mocked, times(1)).delete(any());
	}

	private static Waypoint stored(String name, int id) {
		Waypoint waypoint = new Waypoint(name, "gangland");
		waypoint.setUsedId(id);
		return waypoint;
	}
}

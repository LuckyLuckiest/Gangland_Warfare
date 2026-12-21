package org.luckyraven.gangland.config;

import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.Gangland;
import org.luckyraven.gangland.database.GanglandDatabase;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.model.furniture.Furniture;
import org.luckyraven.keystone.module.ModuleLoader;
import org.luckyraven.keystone.persistence.database.DatabaseHandler;
import org.luckyraven.keystone.persistence.database.DatabaseManager;
import org.luckyraven.keystone.testkit.DatabaseSettingsMocks;
import org.luckyraven.keystone.testkit.DbFiles;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@DisplayName("DatabaseConfig registers the furniture repository before the tables are created")
class DatabaseConfigFurnitureTest {

	@TempDir(cleanup = CleanupMode.NEVER) // Windows: Hikari holds the .db handle past the test
	Path tempDir;

	private GanglandDatabase database;

	@AfterEach
	void tearDown() {
		if (database != null) {
			database.disconnectBackend();
			if (database.getDatabase() != null) {
				database.getDatabase().disconnect();
			}
		}
		DbFiles.release(tempDir);
	}

	@Test
	@DisplayName("SC-8: the registry holds a Furniture repository when the manager initializes the databases")
	void furnitureRepository_registeredBeforeTheSchemaPass() {
		Gangland gangland = mock(Gangland.class);
		when(gangland.getDataFolder()).thenReturn(tempDir.toFile());
		when(gangland.getName()).thenReturn("Gangland");
		when(gangland.getDescription()).thenReturn(new PluginDescriptionFile("Gangland", "0.0.1-TEST", "me.test.Main"));

		ModuleLoader modules = mock(ModuleLoader.class);
		when(modules.loaded()).thenReturn(List.of());

		List<DatabaseHandler> added = new ArrayList<>();
		AtomicBoolean furnitureAtInit = new AtomicBoolean(false);
		DatabaseManager manager = mock(DatabaseManager.class);
		doAnswer(invocation -> added.add(invocation.getArgument(0))).when(manager).addDatabase(any());
		doAnswer(invocation -> {
			GanglandDatabase db = (GanglandDatabase) added.get(0);
			furnitureAtInit.set(db.getRepositoryRegistry().hasRepository(Furniture.class));
			return null;
		}).when(manager).initializeDatabases();
		when(manager.getDatabases()).thenReturn(added);

		try (var settings = mockStatic(Settings.class, CALLS_REAL_METHODS)) {
			settings.when(Settings::getDatabaseType).thenReturn("sqlite");

			database = new DatabaseConfig(gangland).ganglandDatabase(manager, DatabaseSettingsMocks.sqliteOnly(),
			                                                         mock(Settings.class), modules);
		}

		assertTrue(furnitureAtInit.get(), "the furniture table must join the schema pass initializeDatabases runs");
	}
}

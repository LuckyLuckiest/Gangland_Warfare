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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@DisplayName("DatabaseConfig declares no furniture table: Gangland offers no furniture")
class DatabaseConfigNoFurnitureTest {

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
	@DisplayName("the registry holds no Furniture repository when the manager initializes the databases")
	void noFurnitureRepository_atTheSchemaPass() {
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

		// an old test build's "furniture" table may still be in the file: Gangland neither reads nor drops it
		assertFalse(furnitureAtInit.get(), "Gangland must not declare Keystone's furniture table");
	}
}

package org.luckyraven.gangland.file.configuration;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.diagnostics.Fault;
import org.luckyraven.keystone.model.ModelService;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.mockito.InOrder;
import org.mockito.MockedStatic;

import java.io.IOException;
import java.io.StringReader;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("ModelsFile - models.yml through Keystone's config layer")
class ModelsFileTest {

	private MockedStatic<Settings> settings;
	private FileHandler            handler;
	private ModelService           models;
	private ModelsFile             file;

	@BeforeEach
	void setUp() throws IOException {
		settings = mockStatic(Settings.class, CALLS_REAL_METHODS);

		FileManager fileManager = mock(FileManager.class);
		handler = mock(FileHandler.class);
		models  = mock(ModelService.class);
		when(fileManager.getFile("models")).thenReturn(handler);

		YamlConfiguration yaml = new YamlConfiguration();
		yaml.set("Models.a.Built.P.Material", "STONE");
		yaml.set("Models.b.Built.P.Material", "STONE");
		when(handler.getFileConfiguration()).thenReturn(yaml);
		when(models.has("a")).thenReturn(true);

		file = new ModelsFile(fileManager, models);
	}

	@AfterEach
	void tearDown() {
		settings.close();
	}

	@Test
	@DisplayName("initialize passes the pack switch; disabled passes false")
	void initialize_passesThePackSwitch() {
		settings.when(Settings::isResourcePackEnabled).thenReturn(false);
		file.initialize();
		verify(models).load(handler, false);

		settings.when(Settings::isResourcePackEnabled).thenReturn(true);
		file.clear();
		file.initialize();
		verify(models).load(handler, true);
	}

	@Test
	@DisplayName("a second initialize does not load again: the furniture bean and initializeAll both call it")
	void initialize_twice_loadsOnce() {
		settings.when(Settings::isResourcePackEnabled).thenReturn(false);

		file.initialize();
		file.initialize();

		verify(models, times(1)).load(handler, false);
	}

	@Test
	@DisplayName("clear then initialize loads again, as FileManager.onClear does before a reload")
	void clear_thenInitialize_loadsAgain() {
		settings.when(Settings::isResourcePackEnabled).thenReturn(false);
		file.initialize();

		file.clear();
		file.initialize();

		verify(models, times(2)).load(handler, false);
	}

	@Test
	@DisplayName("reload reads the file and loads every time, also after initialize")
	void reload_loadsEveryTime() throws IOException {
		settings.when(Settings::isResourcePackEnabled).thenReturn(false);
		file.initialize();

		file.reload();
		file.reload();

		verify(handler, times(2)).reloadData();
		verify(models, times(3)).load(handler, false);
	}

	@Test
	@DisplayName("reload reads the file from disk again, then returns the faults of the load")
	void reload_readsTheFileAgainAndReturnsFaults() throws IOException {
		settings.when(Settings::isResourcePackEnabled).thenReturn(false);
		List<Fault> faults = List.of(mock(Fault.class));
		when(models.load(handler, false)).thenReturn(faults);

		assertSame(faults, file.reload());

		InOrder order = inOrder(handler, models);
		order.verify(handler).reloadData();
		order.verify(models).load(handler, false);
	}

	@Test
	@DisplayName("loadedCount counts the ids of the file the service holds")
	void loadedCount_countsHeldModels() {
		assertEquals(1, file.loadedCount());
	}

	@Test
	@DisplayName("getFileHandler is the models file of the FileManager")
	void getFileHandler_isTheModelsFile() {
		assertSame(handler, file.getFileHandler());
	}
}

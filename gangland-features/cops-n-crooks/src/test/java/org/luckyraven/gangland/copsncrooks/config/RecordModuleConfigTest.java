package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.database.CriminalRecordRepository;
import org.luckyraven.gangland.copsncrooks.record.CriminalRecord;
import org.luckyraven.gangland.copsncrooks.record.RecordEntry;
import org.luckyraven.gangland.copsncrooks.record.RecordFixture;
import org.luckyraven.gangland.copsncrooks.record.RecordMessages;
import org.luckyraven.gangland.copsncrooks.record.RecordSettings;
import org.luckyraven.gangland.copsncrooks.record.RecordStatus;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Phase;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.testkit.PluginMocks;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.luckyraven.gangland.copsncrooks.record.RecordFixture.STEVE;
import static org.luckyraven.gangland.copsncrooks.record.RecordFixture.T0;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** {@link RecordModuleConfig} (0.22.0 lane record): its three beans, the data-supplier wiring and the saved-row load. */
@DisplayName("RecordModuleConfig - criminal record beans")
class RecordModuleConfigTest {

	@TempDir
	Path tempDir;

	private final RecordModuleConfig config = new RecordModuleConfig();

	@BeforeAll
	static void primeStatics() throws ReflectiveOperationException {
		RecordFixture.primeMessageStatics();
	}

	@Test
	@DisplayName("it stays a @Configuration in the CONFIG phase (the fnd skeleton test pins it)")
	void staysAConfigPhaseConfiguration() {
		Configuration annotation = RecordModuleConfig.class.getAnnotation(Configuration.class);

		assertNotNull(annotation);
		assertEquals(Phase.CONFIG, annotation.phase());
	}

	@Test
	@DisplayName("recordSettings, recordMessages and criminalRecord are @Bean methods")
	void threeBeans() throws NoSuchMethodException {
		for (Method method : List.of(
				RecordModuleConfig.class.getMethod("recordSettings", FileManager.class),
				RecordModuleConfig.class.getMethod("recordMessages", FileManager.class),
				RecordModuleConfig.class.getMethod("criminalRecord", CriminalRecordRepository.class,
				                                   RecordSettings.Source.class))) {
			assertTrue(method.isAnnotationPresent(Bean.class), method.getName() + " is not a @Bean");
		}
	}

	@Test
	@DisplayName("criminalRecord loads the saved rows and wires the repository data supplier to every entry")
	void criminalRecord_loadsAndWiresSupplier() {
		CriminalRecordRepository repository = mock(CriminalRecordRepository.class);
		RecordEntry saved = new RecordEntry(4, STEVE, "Kill_Cop", 150, "Market", T0, RecordStatus.OPEN);
		when(repository.loadAll()).thenReturn(List.of(saved));

		CriminalRecord record = config.criminalRecord(repository, RecordFixture::spec);

		assertEquals(List.of(saved), record.sheet(STEVE));
		@SuppressWarnings("unchecked")
		ArgumentCaptor<Supplier<Collection<RecordEntry>>> supplier = ArgumentCaptor.forClass(Supplier.class);
		verify(repository).setDataSupplier(supplier.capture());
		record.write(STEVE, "Car_Theft", 60, "Docks");
		assertEquals(2, supplier.getValue().get().size(), "autosave and shutdown see every entry");
	}

	@Test
	@DisplayName("recordSettings reads record.yml through the file manager, live")
	void recordSettings_readsTheFile() throws IOException {
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		Files.writeString(tempDir.resolve("record.yml"), "Record:\n   Enabled: false\n   Bounty_Per_Heat: 7.5\n",
		                  StandardCharsets.UTF_8);
		fileManager.addFile(new FileHandler(plugin, tempDir.resolve("record.yml").toFile()), false);

		RecordSettings settings = config.recordSettings(fileManager).get();

		assertFalse(settings.enabled());
		assertEquals(7.5, settings.bountyPerHeat());
		assertEquals(1000, settings.recognized(), "keys the file lacks keep their default");
	}

	@Test
	@DisplayName("recordMessages needs the record_messages file registered: it builds on a file manager that has it")
	void recordMessages_buildsOnAFileManagerThatHasTheFile() throws IOException {
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		Files.writeString(tempDir.resolve("record_messages.yml"), "Pay:\n   Nothing: none\n", StandardCharsets.UTF_8);
		fileManager.addFile(new FileHandler(plugin, tempDir.resolve("record_messages.yml").toFile()), false);

		RecordMessages messages = config.recordMessages(fileManager);

		assertNotNull(messages);
	}

	@Test
	@DisplayName("recordMessages is wired to the file: its Pay.Nothing line is the file's text")
	void recordMessages_rendersTheFileText() throws IOException {
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		Files.writeString(tempDir.resolve("record_messages.yml"), "Pay:\n   Nothing: \"nothing owed marker\"\n",
		                  StandardCharsets.UTF_8);
		fileManager.addFile(new FileHandler(plugin, tempDir.resolve("record_messages.yml").toFile()), false);

		String line = config.recordMessages(fileManager).format(RecordMessages.Key.PAY_NOTHING, Map.of());

		assertTrue(line.contains("nothing owed marker"), line);
	}

	@Test
	@DisplayName("the recordSettings bean is live: after the files are reloaded (/glw reload) the same source reads the new values")
	void recordSettings_followsAReload() throws IOException {
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		Path        file        = tempDir.resolve("record.yml");
		Files.writeString(file, "Record:\n   Bounty_Per_Heat: 7.5\n", StandardCharsets.UTF_8);
		fileManager.addFile(new FileHandler(plugin, file.toFile()), false);
		RecordSettings.Source source = config.recordSettings(fileManager);
		assertEquals(7.5, source.get().bountyPerHeat());

		Files.writeString(file, "Record:\n   Bounty_Per_Heat: 2.5\n   Enabled: false\n", StandardCharsets.UTF_8);
		fileManager.reloadFiles();

		assertEquals(2.5, source.get().bountyPerHeat());
		assertFalse(source.get().enabled());
	}
}

package org.luckyraven.gangland.copsncrooks.database;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.record.RecordEntry;
import org.luckyraven.gangland.copsncrooks.record.RecordStatus;
import org.luckyraven.keystone.persistence.database.DatabaseHandler;
import org.luckyraven.keystone.persistence.database.backend.SqliteBackend;
import org.luckyraven.keystone.persistence.database.schema.TableSchemas;
import org.luckyraven.keystone.persistence.repository.Repository;
import org.luckyraven.keystone.testkit.DbFiles;
import org.luckyraven.keystone.testkit.PluginMocks;
import org.luckyraven.keystone.testkit.SqliteDbs;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/** {@link CriminalRecordRepository} (0.22.0, P-REC-1 "it survives restarts"): real SQLite through the DatabaseBackend SPI. */
@DisplayName("CriminalRecordRepository - real SQLite")
class CriminalRecordRepositoryTest {

	private static final UUID STEVE = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
	private static final UUID ALEX  = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
	private static final long WHEN  = 1_700_000_000_123L;

	@TempDir(cleanup = CleanupMode.NEVER)   // Windows: Hikari/SQLite holds the .db handle past the test
	Path tempDir;

	private SqliteBackend            backend;
	private CriminalRecordRepository repository;

	@BeforeEach
	void setUp() throws SQLException {
		backend = new SqliteBackend();
		backend.connect(SqliteDbs.file(tempDir.resolve("record.db")));
		backend.applySchema(TableSchemas.fromTable(new CriminalRecordTable()));

		repository = new CriminalRecordRepository(PluginMocks.plugin(tempDir), mock(DatabaseHandler.class), backend);
	}

	@AfterEach
	void tearDown() {
		backend.disconnect();
		DbFiles.release(tempDir);
	}

	private static RecordEntry entry(long id, UUID uuid, String crime, int heat, String district, RecordStatus status) {
		return new RecordEntry(id, uuid, crime, heat, district, WHEN, status);
	}

	private Map<Long, RecordEntry> loadedById() {
		return repository.loadAll().stream().collect(Collectors.toMap(RecordEntry::id, Function.identity()));
	}

	@Test
	@DisplayName("it is the repository of RecordEntry and the table is criminal_record")
	void isARepositoryOfRecordEntries() {
		Repository annotation = CriminalRecordRepository.class.getAnnotation(Repository.class);

		assertNotNull(annotation, "@Repository so the module scan registers it");
		assertEquals(RecordEntry.class, annotation.value());
		assertEquals("criminal_record", new CriminalRecordTable().getName());
	}

	@Test
	@DisplayName("a saved entry round-trips every column, with a millisecond timestamp")
	void roundTripAllColumns() {
		repository.save(entry(1, STEVE, "Kill_Cop", 150, "Market", RecordStatus.OPEN));

		Collection<RecordEntry> loaded = repository.loadAll();

		assertEquals(1, loaded.size());
		assertEquals(new RecordEntry(1, STEVE, "Kill_Cop", 150, "Market", WHEN, RecordStatus.OPEN),
		             loaded.iterator().next());
	}

	@Test
	@DisplayName("OPEN, SERVED and PAID all survive the round trip")
	void statusRoundTrip() {
		repository.saveAll(List.of(entry(1, STEVE, "Kill_Cop", 150, "Market", RecordStatus.OPEN),
		                           entry(2, STEVE, "Car_Theft", 60, "Docks", RecordStatus.SERVED),
		                           entry(3, ALEX, "Store_Robbery", 200, "Market", RecordStatus.PAID)));

		Map<Long, RecordEntry> loaded = loadedById();

		assertEquals(3, loaded.size());
		assertEquals(RecordStatus.OPEN, loaded.get(1L).status());
		assertEquals(RecordStatus.SERVED, loaded.get(2L).status());
		assertEquals(RecordStatus.PAID, loaded.get(3L).status());
		assertEquals(ALEX, loaded.get(3L).uuid());
	}

	@Test
	@DisplayName("saving the same id again replaces the row: a status change is an update, not a second row")
	void saveSameIdUpdates() {
		repository.save(entry(1, STEVE, "Kill_Cop", 150, "Market", RecordStatus.OPEN));
		repository.save(entry(1, STEVE, "Kill_Cop", 150, "Market", RecordStatus.SERVED));

		Collection<RecordEntry> loaded = repository.loadAll();

		assertEquals(1, loaded.size());
		assertEquals(RecordStatus.SERVED, loaded.iterator().next().status());
	}

	@Test
	@DisplayName("a district with a space or a non-ASCII letter keeps its name")
	void districtNamesKeepCharacters() {
		repository.save(entry(1, STEVE, "Car_Theft", 60, "Old Town Ñande", RecordStatus.OPEN));

		assertEquals("Old Town Ñande", repository.loadAll().iterator().next().district());
	}

	@Test
	@DisplayName("an empty table loads nothing")
	void emptyLoad() {
		assertTrue(repository.loadAll().isEmpty());
	}

	@Test
	@DisplayName("delete removes only that row")
	void deleteRemovesOneRow() {
		repository.save(entry(1, STEVE, "Kill_Cop", 150, "Market", RecordStatus.OPEN));
		repository.save(entry(2, STEVE, "Car_Theft", 60, "Docks", RecordStatus.OPEN));

		repository.delete(entry(1, STEVE, "Kill_Cop", 150, "Market", RecordStatus.OPEN));

		Map<Long, RecordEntry> loaded = loadedById();
		assertEquals(1, loaded.size());
		assertTrue(loaded.containsKey(2L));
	}

	@Test
	@DisplayName("a second repository on the same database sees the rows (restart)")
	void survivesRestart() {
		repository.save(entry(5, STEVE, "Kill_Cop", 150, "Market", RecordStatus.OPEN));

		CriminalRecordRepository restarted = new CriminalRecordRepository(PluginMocks.plugin(tempDir),
		                                                                  mock(DatabaseHandler.class), backend);

		assertEquals(5L, restarted.loadAll().iterator().next().id());
	}
}

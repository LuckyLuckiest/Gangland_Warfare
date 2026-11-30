package org.luckyraven.gangland.copsncrooks.database;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.hunter.license.HunterLicense;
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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/** {@link HunterLicenseRepository} (0.22.0, P-LIC-1 "persisted"): real SQLite through the DatabaseBackend SPI. */
@DisplayName("HunterLicenseRepository - real SQLite")
class HunterLicenseRepositoryTest {

	private static final UUID STEVE = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
	private static final UUID ALEX  = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
	private static final long WHEN  = 1_800_000_000_123L;

	@TempDir(cleanup = CleanupMode.NEVER)   // Windows: Hikari/SQLite holds the .db handle past the test
	Path tempDir;

	private SqliteBackend           backend;
	private HunterLicenseRepository repository;

	@BeforeEach
	void setUp() throws SQLException {
		backend = new SqliteBackend();
		backend.connect(SqliteDbs.file(tempDir.resolve("license.db")));
		backend.applySchema(TableSchemas.fromTable(new HunterLicenseTable()));

		repository = new HunterLicenseRepository(PluginMocks.plugin(tempDir), mock(DatabaseHandler.class), backend);
	}

	@AfterEach
	void tearDown() {
		backend.disconnect();
		DbFiles.release(tempDir);
	}

	@Test
	@DisplayName("it is the repository of HunterLicense and the table is hunter_license")
	void isARepositoryOfLicences() {
		Repository annotation = HunterLicenseRepository.class.getAnnotation(Repository.class);

		assertNotNull(annotation, "@Repository so the module scan registers it");
		assertEquals(HunterLicense.class, annotation.value());
		assertEquals("hunter_license", new HunterLicenseTable().getName());
	}

	@Test
	@DisplayName("a saved licence round-trips with its millisecond expiry")
	void roundTrip() {
		repository.save(new HunterLicense(STEVE, WHEN));

		Collection<HunterLicense> loaded = repository.loadAll();

		assertEquals(List.of(new HunterLicense(STEVE, WHEN)), List.copyOf(loaded));
	}

	@Test
	@DisplayName("saving the same player again replaces the row: a renewal is an update, not a second licence")
	void renewalUpdates() {
		repository.save(new HunterLicense(STEVE, WHEN));
		repository.save(new HunterLicense(STEVE, WHEN + 86_400_000L));

		Collection<HunterLicense> loaded = repository.loadAll();

		assertEquals(1, loaded.size());
		assertEquals(WHEN + 86_400_000L, loaded.iterator().next().expiresAt());
	}

	@Test
	@DisplayName("several licences, and a delete removes only its own row")
	void manyAndDelete() {
		repository.saveAll(List.of(new HunterLicense(STEVE, WHEN), new HunterLicense(ALEX, WHEN + 1)));
		assertEquals(2, repository.loadAll().size());

		repository.delete(new HunterLicense(STEVE, WHEN));

		List<HunterLicense> left = List.copyOf(repository.loadAll());
		assertEquals(1, left.size());
		assertEquals(ALEX, left.get(0).playerId());
		assertTrue(repository.loadAll().stream().noneMatch(row -> row.playerId().equals(STEVE)));
	}
}

package org.luckyraven.gangland.copsncrooks.database;

import lombok.CustomLog;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.record.RecordEntry;
import org.luckyraven.gangland.copsncrooks.record.RecordStatus;
import org.luckyraven.keystone.persistence.database.DatabaseHandler;
import org.luckyraven.keystone.persistence.database.backend.DatabaseBackend;
import org.luckyraven.keystone.persistence.database.component.Table;
import org.luckyraven.keystone.persistence.repository.AbstractRepository;
import org.luckyraven.keystone.persistence.repository.Repository;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Saves the criminal record. Its data supplier ({@code CriminalRecord#all}) is wired where the record is created.
 *
 * @since 0.22.0
 */
@CustomLog
@Repository(RecordEntry.class)
public class CriminalRecordRepository extends AbstractRepository<RecordEntry> {

	private final CriminalRecordTable table;

	public CriminalRecordRepository(JavaPlugin plugin, DatabaseHandler databaseHandler, DatabaseBackend backend) {
		super(plugin, databaseHandler, backend);
		this.table = new CriminalRecordTable();
	}

	@Override
	protected Collection<RecordEntry> doLoadAll() throws SQLException {
		List<RecordEntry> entries = new ArrayList<>();

		for (Object[] row : tableBackend().selectAll()) {
			int v = 0;

			long   id        = ((Number) row[v++]).longValue();
			String rawUuid   = String.valueOf(row[v++]);
			String crimeId   = String.valueOf(row[v++]);
			int    heat      = ((Number) row[v++]).intValue();
			String district  = String.valueOf(row[v++]);
			long   at        = ((Number) row[v++]).longValue();
			String rawStatus = String.valueOf(row[v]);

			UUID         uuid;
			RecordStatus status;
			try {
				uuid = UUID.fromString(rawUuid);
				status = RecordStatus.valueOf(rawStatus);
			} catch (IllegalArgumentException e) {
				log.warn("Skipping criminal_record row {} with a malformed uuid or unknown status", id);
				continue;
			}

			entries.add(new RecordEntry(id, uuid, crimeId, heat, district, at, status));
		}

		return entries;
	}

	@Override
	protected <E> Consumer<E> processSave() {
		return null;
	}

	@Override
	protected Table<RecordEntry> getTable() {
		return table;
	}

	@Override
	protected void doDelete(RecordEntry data) throws SQLException {
		tableBackend().delete("id = ?", data.id());
	}
}

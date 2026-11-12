package org.luckyraven.gangland.copsncrooks.database;

import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.record.RecordEntry;
import org.luckyraven.keystone.persistence.database.DatabaseHandler;
import org.luckyraven.keystone.persistence.database.backend.DatabaseBackend;
import org.luckyraven.keystone.persistence.database.component.Table;
import org.luckyraven.keystone.persistence.repository.AbstractRepository;

import java.sql.SQLException;
import java.util.Collection;
import java.util.function.Consumer;

/**
 * Saves the criminal record. TDD skeleton: not yet annotated {@code @Repository}; its data supplier
 * ({@code CriminalRecord#all}) is wired where the record is created.
 *
 * @since 0.22.0
 */
public class CriminalRecordRepository extends AbstractRepository<RecordEntry> {

	private final CriminalRecordTable table;

	public CriminalRecordRepository(JavaPlugin plugin, DatabaseHandler databaseHandler, DatabaseBackend backend) {
		super(plugin, databaseHandler, backend);
		this.table = new CriminalRecordTable();
	}

	@Override
	protected Collection<RecordEntry> doLoadAll() throws SQLException {
		throw new UnsupportedOperationException("TDD stub");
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
		throw new UnsupportedOperationException("TDD stub");
	}
}

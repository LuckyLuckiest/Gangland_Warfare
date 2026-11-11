package org.luckyraven.gangland.copsncrooks.database;

import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.world.TempBlockRow;
import org.luckyraven.keystone.persistence.database.DatabaseHandler;
import org.luckyraven.keystone.persistence.database.backend.DatabaseBackend;
import org.luckyraven.keystone.persistence.database.component.Table;
import org.luckyraven.keystone.persistence.repository.AbstractRepository;
import org.luckyraven.keystone.persistence.repository.Repository;

import java.sql.SQLException;
import java.util.Collection;
import java.util.function.Consumer;

/** Persists the temporary-block snapshot rows so a crash or a stop never loses an original. */
@Repository(TempBlockRow.class)
public class TempBlockRepository extends AbstractRepository<TempBlockRow> {

	private final TempBlockTable tempBlockTable;

	public TempBlockRepository(JavaPlugin plugin, DatabaseHandler databaseHandler, DatabaseBackend backend) {
		super(plugin, databaseHandler, backend);
		this.tempBlockTable = new TempBlockTable();
	}

	@Override
	protected Collection<TempBlockRow> doLoadAll() throws SQLException {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	protected <E> Consumer<E> processSave() {
		return null;
	}

	@Override
	protected Table<TempBlockRow> getTable() {
		return tempBlockTable;
	}

	@Override
	protected void doDelete(TempBlockRow data) throws SQLException {
		throw new UnsupportedOperationException("TDD stub");
	}
}

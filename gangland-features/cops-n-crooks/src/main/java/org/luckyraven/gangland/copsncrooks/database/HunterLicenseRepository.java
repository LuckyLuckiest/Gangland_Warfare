package org.luckyraven.gangland.copsncrooks.database;

import lombok.CustomLog;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.hunter.license.HunterLicense;
import org.luckyraven.keystone.persistence.database.DatabaseHandler;
import org.luckyraven.keystone.persistence.database.backend.DatabaseBackend;
import org.luckyraven.keystone.persistence.database.component.Table;
import org.luckyraven.keystone.persistence.repository.AbstractRepository;
import org.luckyraven.keystone.persistence.repository.Repository;

import java.sql.SQLException;
import java.util.Collection;
import java.util.function.Consumer;

/**
 * Saves the bounty hunter licences. Its data supplier is wired by the {@code LicenseService} that owns them.
 *
 * @since 0.22.0
 */
@CustomLog
@Repository(HunterLicense.class)
public class HunterLicenseRepository extends AbstractRepository<HunterLicense> {

	private final HunterLicenseTable table;

	public HunterLicenseRepository(JavaPlugin plugin, DatabaseHandler databaseHandler, DatabaseBackend backend) {
		super(plugin, databaseHandler, backend);
		this.table = new HunterLicenseTable();
	}

	@Override
	protected Collection<HunterLicense> doLoadAll() throws SQLException {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	protected <E> Consumer<E> processSave() {
		return null;
	}

	@Override
	protected Table<HunterLicense> getTable() {
		return table;
	}

	@Override
	protected void doDelete(HunterLicense data) throws SQLException {
		throw new UnsupportedOperationException("TDD stub");
	}
}

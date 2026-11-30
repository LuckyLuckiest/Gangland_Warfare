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
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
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
		List<HunterLicense> licences = new ArrayList<>();

		for (Object[] row : tableBackend().selectAll()) {
			String rawUuid = String.valueOf(row[0]);
			long   expires = ((Number) row[1]).longValue();

			UUID uuid;
			try {
				uuid = UUID.fromString(rawUuid);
			} catch (IllegalArgumentException e) {
				log.warn("Skipping hunter_license row with a malformed uuid {}", rawUuid);
				continue;
			}

			licences.add(new HunterLicense(uuid, expires));
		}

		return licences;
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
		tableBackend().delete("player_uuid = ?", data.playerId().toString());
	}
}

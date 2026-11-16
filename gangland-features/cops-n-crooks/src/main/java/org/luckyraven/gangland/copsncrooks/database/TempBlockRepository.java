package org.luckyraven.gangland.copsncrooks.database;

import lombok.CustomLog;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.world.BlockKey;
import org.luckyraven.gangland.copsncrooks.world.TempBlockRow;
import org.luckyraven.gangland.copsncrooks.world.TempBlockStore;
import org.luckyraven.keystone.persistence.database.DatabaseHandler;
import org.luckyraven.keystone.persistence.database.backend.DatabaseBackend;
import org.luckyraven.keystone.persistence.database.component.Table;
import org.luckyraven.keystone.persistence.repository.AbstractRepository;
import org.luckyraven.keystone.persistence.repository.Repository;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Persists the temporary-block snapshot rows so a crash or a stop never loses an original. */
@Repository(TempBlockRow.class)
@CustomLog
public class TempBlockRepository extends AbstractRepository<TempBlockRow> implements TempBlockStore {

	private static final int DELETE_CHUNK = 500;

	private final TempBlockTable tempBlockTable;

	// ponytail: kept for the session, 8 bytes per restored block; prune if a server restores millions between restarts
	private final Set<Long> deletedIds = ConcurrentHashMap.newKeySet();

	public TempBlockRepository(JavaPlugin plugin, DatabaseHandler databaseHandler, DatabaseBackend backend) {
		super(plugin, databaseHandler, backend);
		this.tempBlockTable = new TempBlockTable();
	}

	@Override
	protected Collection<TempBlockRow> doLoadAll() throws SQLException {
		List<TempBlockRow> rows = new ArrayList<>();

		for (Object[] result : tableBackend().selectAll()) {
			int v = 0;

			long   id      = ((Number) result[v++]).longValue();
			long   setId   = ((Number) result[v++]).longValue();
			String world   = result[v] == null ? null : String.valueOf(result[v]);
			v++;
			int    x       = ((Number) result[v++]).intValue();
			int    y       = ((Number) result[v++]).intValue();
			int    z       = ((Number) result[v++]).intValue();
			String data    = String.valueOf(result[v++]);
			String owner   = String.valueOf(result[v++]);
			long   restore = ((Number) result[v]).longValue();

			if (world == null) {
				log.warn("Skipping a temp block row {} without a world", id);
				continue;
			}
			rows.add(new TempBlockRow(id, setId, new BlockKey(world, x, y, z), data, owner, restore));
		}

		return rows;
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
		tableBackend().delete("id = ?", data.id());
	}

	/** Synchronous on purpose: an async write can land after a later delete and bring the row back (J1). */
	@Override
	public void save(TempBlockRow data) {
		deletedIds.remove(data.id());
		try {
			tableBackend().upsert(data);
		} catch (SQLException exception) {
			throw new IllegalStateException("cop_temp_block save failed: " + exception.getMessage(), exception);
		}
	}

	@Override
	public void delete(TempBlockRow data) {
		deletedIds.add(data.id());
		try {
			doDelete(data);
		} catch (SQLException exception) {
			throw new IllegalStateException("cop_temp_block delete failed: " + exception.getMessage(), exception);
		}
	}

	/** One synchronous transaction for the whole set; async saveAll could land after a later delete (J1). */
	@Override
	public void saveSet(Collection<TempBlockRow> rows) {
		if (rows.isEmpty()) {
			return;
		}
		rows.forEach(row -> deletedIds.remove(row.id()));
		try {
			tableBackend().upsertAll(rows);
		} catch (SQLException exception) {
			throw new IllegalStateException("cop_temp_block saveSet failed: " + exception.getMessage(), exception);
		}
	}

	/** Deletes by row id in chunks of {@link #DELETE_CHUNK}; marks the ids first so a queued autosave cannot resurrect them. */
	@Override
	public void deleteRows(Collection<TempBlockRow> rows) {
		if (rows.isEmpty()) {
			return;
		}
		List<Long> ids = new ArrayList<>(rows.size());
		for (TempBlockRow row : rows) {
			deletedIds.add(row.id());
			ids.add(row.id());
		}
		try {
			for (int from = 0; from < ids.size(); from += DELETE_CHUNK) {
				List<Long> chunk = ids.subList(from, Math.min(from + DELETE_CHUNK, ids.size()));
				tableBackend().delete("id IN (" + "?,".repeat(chunk.size() - 1) + "?)", chunk.toArray());
			}
		} catch (SQLException exception) {
			throw new IllegalStateException("cop_temp_block deleteRows failed: " + exception.getMessage(), exception);
		}
	}

	/** The async autosave upsert can land after a delete; re-delete every row removed meanwhile (T-1004). */
	@Override
	public void saveAllChecked(Collection<TempBlockRow> collection, Consumer<Boolean> onResult) {
		List<TempBlockRow> copy = new ArrayList<>(collection);
		super.saveAllChecked(collection, saved -> {
			for (TempBlockRow row : copy) {
				if (!deletedIds.contains(row.id())) {
					continue;
				}
				try {
					doDelete(row);
				} catch (SQLException | RuntimeException exception) {
					log.warn("cop_temp_block re-delete of {} failed: {}", row.id(), exception.getMessage());
				}
			}
			if (onResult != null) {
				onResult.accept(saved);
			}
		});
	}
}

package org.luckyraven.gangland.copsncrooks.database;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.world.BlockKey;
import org.luckyraven.gangland.copsncrooks.world.TempBlockRow;
import org.luckyraven.keystone.persistence.database.DatabaseHandler;
import org.luckyraven.keystone.persistence.database.backend.DatabaseBackend;
import org.luckyraven.keystone.persistence.database.component.Table;
import org.luckyraven.keystone.persistence.repository.AbstractRepository;
import org.luckyraven.keystone.persistence.repository.Repository;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Persists the temporary-block snapshot rows so a crash or a stop never loses an original. */
@Repository(TempBlockRow.class)
@CustomLog
public class TempBlockRepository extends AbstractRepository<TempBlockRow> {

	private final TempBlockTable tempBlockTable;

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
		try {
			tableBackend().upsert(data);
		} catch (SQLException exception) {
			throw new IllegalStateException("cop_temp_block save failed: " + exception.getMessage(), exception);
		}
	}

	@Override
	public void delete(TempBlockRow data) {
		try {
			doDelete(data);
		} catch (SQLException exception) {
			throw new IllegalStateException("cop_temp_block delete failed: " + exception.getMessage(), exception);
		}
	}

	@Override
	public void saveAllChecked(Collection<TempBlockRow> collection, Consumer<Boolean> onResult) {
		if (getPlugin().isEnabled() && !Bukkit.isPrimaryThread()) {
			Bukkit.getScheduler().runTask(getPlugin(), () -> saveAllChecked(collection, onResult));
			return;
		}
		boolean saved = false;
		try {
			tableBackend().upsertAll(new ArrayList<>(collection));
			saved = true;
		} catch (SQLException | RuntimeException exception) {
			log.warn("cop_temp_block autosave failed ({}); the next autosave retries", exception.getMessage());
		} finally {
			if (onResult != null) {
				onResult.accept(saved);
			}
		}
	}
}

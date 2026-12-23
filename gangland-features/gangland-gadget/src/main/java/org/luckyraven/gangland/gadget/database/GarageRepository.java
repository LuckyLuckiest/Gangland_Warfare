package org.luckyraven.gangland.gadget.database;

import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.data.region.RegionShape;
import org.luckyraven.gangland.gadget.car.garage.Garage;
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

/** Loads every garage row whatever its world. */
@Repository(Garage.class)
public class GarageRepository extends AbstractRepository<Garage> {

	private final GarageTable garageTable = new GarageTable();

	public GarageRepository(JavaPlugin plugin, DatabaseHandler databaseHandler, DatabaseBackend backend) {
		super(plugin, databaseHandler, backend);
	}

	@Override
	protected Collection<Garage> doLoadAll() throws SQLException {
		List<Garage> garages = new ArrayList<>();

		for (Object[] row : tableBackend().selectAll()) {
			RegionShape.Cuboid box = new RegionShape.Cuboid(integer(row[3]), integer(row[4]), integer(row[5]),
			                                                integer(row[6]), integer(row[7]), integer(row[8]));
			Garage.Spot spot = row[9] == null ? null : new Garage.Spot(
					((Number) row[9]).doubleValue(), ((Number) row[10]).doubleValue(),
					((Number) row[11]).doubleValue(), ((Number) row[12]).floatValue());
			garages.add(new Garage(integer(row[0]), String.valueOf(row[1]), String.valueOf(row[2]), box, spot));
		}

		return garages;
	}

	private static int integer(Object raw) {
		return ((Number) raw).intValue();
	}

	@Override
	protected <E> Consumer<E> processSave() {
		return null;
	}

	@Override
	protected Table<Garage> getTable() {
		return garageTable;
	}

	@Override
	protected void doDelete(Garage data) throws SQLException {
		tableBackend().delete("id = ?", data.id());
	}

}

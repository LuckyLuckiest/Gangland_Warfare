package org.luckyraven.gangland.database.repositories.waypoint;

import lombok.CustomLog;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.Gangland;
import org.luckyraven.gangland.data.teleportation.Waypoint;
import org.luckyraven.gangland.database.tables.waypoint.WaypointTable;
import org.luckyraven.keystone.persistence.database.DatabaseHandler;
import org.luckyraven.keystone.persistence.database.backend.DatabaseBackend;
import org.luckyraven.keystone.persistence.database.component.Table;
import org.luckyraven.keystone.persistence.repository.AbstractRepository;
import org.luckyraven.keystone.persistence.repository.Repository;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

@CustomLog
@Repository(Waypoint.class)
public class WaypointRepository extends AbstractRepository<Waypoint> {

	/** A SQL NULL reads as 0; any other value is read through Number (MySQL may return Long/BigDecimal). */
	private static Number num(Object raw) {
		return raw instanceof Number number ? number : 0;
	}

	private final WaypointTable waypointTable;
	private final Set<Integer>  skippedIds;
	private       int           highestStoredId;
	private       boolean       loaded;

	public WaypointRepository(JavaPlugin plugin, DatabaseHandler databaseHandler, DatabaseBackend backend) {
		super(plugin, databaseHandler, backend);

		this.waypointTable = new WaypointTable();
		this.skippedIds    = new HashSet<>();
	}

	/** The highest id of every row the last load saw, rows skipped for an unknown type included. */
	public int getHighestStoredId() {
		return highestStoredId;
	}

	/** False when the last load failed: the table then holds rows nobody here knows about. */
	public boolean isLoaded() {
		return loaded;
	}

	/** The ids of the rows the last load skipped for an unknown type (R35): those rows keep their ids. */
	public Set<Integer> getSkippedIds() {
		return Collections.unmodifiableSet(skippedIds);
	}

	@Override
	protected Collection<Waypoint> doLoadAll() throws SQLException {
		loaded = false;

		List<Waypoint> waypoints = new ArrayList<>();
		List<Object[]> data      = tableBackend().selectAll();

		highestStoredId = 0;
		skippedIds.clear();

		for (Object[] result : data) {
			int    v        = 0;
			int    id       = num(result[v++]).intValue();
			// before the unknown-type skip: the next created waypoint must never reuse that row's id
			highestStoredId = Math.max(highestStoredId, id);
			int    gangId   = num(result[v++]).intValue();
			String name     = String.valueOf(result[v++]);
			String world    = String.valueOf(result[v++]);
			double x        = num(result[v++]).doubleValue();
			double y        = num(result[v++]).doubleValue();
			double z        = num(result[v++]).doubleValue();
			double yaw      = num(result[v++]).doubleValue();
			double pitch    = num(result[v++]).doubleValue();
			String type     = String.valueOf(result[v++]);
			int    shield   = num(result[v++]).intValue();
			int    timer    = num(result[v++]).intValue();
			int    cooldown = num(result[v++]).intValue();
			double cost     = num(result[v++]).doubleValue();
			double radius   = num(result[v]).doubleValue();

			// R35: a type this version does not know (a row written by a newer one) skips the row, not the whole load
			Waypoint.WaypointType waypointType;
			try {
				waypointType = Waypoint.WaypointType.valueOf(type.toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException e) {
				log.warn("Skipping waypoint '{}' (id {}): unknown type '{}'.", name, id, type);
				skippedIds.add(id);
				continue;
			}

			Waypoint waypoint = new Waypoint(name, Gangland.FULL_PREFIX);
			waypoint.setUsedId(id);
			waypoint.setCoordinates(world, x, y, z, (float) yaw, (float) pitch);
			waypoint.setType(waypointType);
			waypoint.setGangId(gangId);
			waypoint.setTimer(timer);
			waypoint.setCooldown(cooldown);
			waypoint.setShield(shield);
			waypoint.setCost(cost);
			waypoint.setRadius(radius);

			waypoints.add(waypoint);
		}

		loaded = true;
		return waypoints;
	}

	@Override
	protected <E> Consumer<E> processSave() {
		return null;
	}

	@Override
	protected Table<Waypoint> getTable() {
		return waypointTable;
	}

	@Override
	protected void doDelete(Waypoint data) throws SQLException {
		tableBackend().delete("id = ?", data.getUsedId());
	}
}

package org.luckyraven.gangland.data.teleportation;

import lombok.CustomLog;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.core.permission.OpenPermissions;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.permission.PermissionManager;
import org.luckyraven.gangland.database.GanglandDatabase;
import org.luckyraven.gangland.database.repositories.waypoint.WaypointRepository;
import org.luckyraven.keystone.persistence.repository.IRepository;

import java.util.*;

@CustomLog
public class WaypointManager implements BeanLifecycle, WaypointLookupContract {

	private final GanglandDatabase       database;
	private final PermissionManager      permissionManager;
	private final Map<Integer, Waypoint> waypoints;
	private final Map<Player, Waypoint>  selectedWaypoints;

	public WaypointManager(GanglandDatabase database, PermissionManager permissionManager) {
		this.database          = database;
		this.permissionManager = permissionManager;
		this.waypoints         = new HashMap<>();
		this.selectedWaypoints = new HashMap<>();
	}

	public void initialize() {
		IRepository<Waypoint> repository = database.getRepositoryRegistry().getRepository(Waypoint.class);

		Collection<Waypoint> loaded = repository.loadAll();
		int                  maxId  = 0;

		for (Waypoint waypoint : loaded) {
			int id = waypoint.getUsedId();

			if (id > maxId) maxId = id;

			OpenPermissions.register(permissionManager, "waypoint." + id);
			OpenPermissions.register(permissionManager, waypoint.getPermission());
			waypoints.put(id, waypoint);
		}

		// a row skipped for an unknown type (R35) stays in the table: its id is never handed out again
		if (repository instanceof WaypointRepository stored) maxId = Math.max(maxId, stored.getHighestStoredId());
		Waypoint.setID(maxId);

		repository.setDataSupplier(waypoints::values);
	}

	public void add(Waypoint waypoint) {
		waypoints.put(waypoint.getUsedId(), waypoint);
	}

	public void clear() {
		Waypoint.setID(0);
		waypoints.clear();
		selectedWaypoints.clear();
	}

	@Override
	public void onClear() {
		clear();
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		initialize();
	}

	@Nullable
	public Waypoint get(int id) {
		return waypoints.get(id);
	}

	@Nullable
	public Waypoint get(String name) {
		return waypoints.values()
				.stream().filter(waypoint -> waypoint.getName().equalsIgnoreCase(name)).findFirst().orElse(null);
	}

	/**
	 * The closest waypoint of {@code type} in the same world as {@code at} (by name) whose world is loaded; {@code null}
	 * when there is none.
	 */
	@Nullable
	public Waypoint nearest(Location at, Waypoint.WaypointType type) {
		if (at == null || at.getWorld() == null) return null;

		String   world = at.getWorld().getName();
		Waypoint best  = null;
		double   bestD = Double.MAX_VALUE;

		for (Waypoint waypoint : waypoints.values()) {
			if (waypoint.getType() != type || !world.equals(waypoint.getWorld())) continue;

			Location location = waypoint.getLocation();
			if (location == null) continue;

			double distance = location.distanceSquared(at);
			if (distance < bestD) {
				bestD = distance;
				best  = waypoint;
			}
		}

		return best;
	}

	/**
	 * Deletes the waypoint and closes the gap in the ids, in memory at once and in the table through the repository.
	 * Every write goes through the repository because only its writes keep their order: an autosave that copied the old
	 * rows runs before them and cannot bring a row back (T-1288). Main thread only.
	 */
	public void delete(Waypoint waypoint) {
		IRepository<Waypoint> repository = database.getRepositoryRegistry().getRepository(Waypoint.class);

		waypoints.remove(waypoint.getUsedId());
		selectedWaypoints.values().removeIf(selected -> selected == waypoint);

		Set<Integer> skipped = Set.of();
		if (repository instanceof WaypointRepository stored) {
			// after a failed load the table holds rows nobody here knows about: renumbering would write over them
			if (!stored.isLoaded()) {
				repository.delete(waypoint);
				return;
			}
			// a row skipped at load (R35) keeps its row and its id, the loaded waypoints are renumbered around it
			skipped = stored.getSkippedIds();
		}

		List<Waypoint> ordered = new ArrayList<>(waypoints.values());
		ordered.sort(Comparator.comparingInt(Waypoint::getUsedId));

		Set<Integer>   freedIds = new HashSet<>(Set.of(waypoint.getUsedId()));
		List<Waypoint> moved    = new ArrayList<>();
		int            nextId   = 1;
		for (Waypoint kept : ordered) {
			int id = kept.getUsedId();
			if (id < 1) continue;   // read from a row with no numeric id (T-261)

			while (skipped.contains(nextId)) nextId++;
			if (id != nextId) {
				kept.setUsedId(nextId);
				moved.add(kept);
				freedIds.add(id);
			}
			nextId++;
		}

		waypoints.clear();
		for (Waypoint kept : ordered) waypoints.put(kept.getUsedId(), kept);
		freedIds.removeAll(waypoints.keySet());

		// the moved rows first, then the ids nobody holds any more: a crash between the two leaves a row twice, never none
		if (!moved.isEmpty()) repository.saveAll(moved);
		for (int id : freedIds) {
			Waypoint oldRow = new Waypoint("", "");
			oldRow.setUsedId(id);
			repository.delete(oldRow);
		}

		int maxId = skipped.stream().mapToInt(Integer::intValue).max().orElse(0);
		for (int id : waypoints.keySet()) maxId = Math.max(maxId, id);
		Waypoint.setID(maxId);
	}

	public void playerSelect(Player player, Waypoint waypoint) {
		selectedWaypoints.put(player, waypoint);
	}

	public Waypoint getSelected(Player player) {
		return selectedWaypoints.get(player);
	}

	public Waypoint playerDeselect(Player player) {
		return selectedWaypoints.remove(player);
	}

	public Map<Integer, Waypoint> getWaypoints() {
		return Collections.unmodifiableMap(waypoints);
	}

	public int size() {
		return waypoints.size();
	}

	@Override
	public String toString() {
		return String.format("waypoints=%s", waypoints);
	}

}

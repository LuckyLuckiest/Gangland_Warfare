package org.luckyraven.gangland.copsncrooks.integration.detainment;

import org.bukkit.Location;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseExitContract;
import org.luckyraven.gangland.copsncrooks.jail.JailExitRegistry;
import org.luckyraven.gangland.data.teleportation.Waypoint;
import org.luckyraven.gangland.data.teleportation.WaypointLookupContract;

/**
 * Resolves the teleport target for a jail release using a cascading fallback:
 * <ol>
 *   <li>Per-jail exit (set via {@code /glw jail setexit <id>}).</li>
 *   <li>Global exit (set via {@code /glw jail setexit} with no arg).</li>
 *   <li>Configured fallback waypoint ({@code Detainment.Fallback_Exit_Waypoint} in copsncrooks/detainment.yml).</li>
 *   <li>Any other waypoint in the waypoint manager.</li>
 *   <li>{@code null} — caller skips the teleport and the player stays where they are.</li>
 * </ol>
 */
public final class GanglandReleaseExitContract implements ReleaseExitContract {

	private final JailExitRegistry jailExitRegistry;
	private final WaypointLookupContract  waypointManager;
	private final DetainmentSettings      settings;

	public GanglandReleaseExitContract(JailExitRegistry jailExitRegistry, WaypointLookupContract waypointManager,
	                                   DetainmentSettings settings) {
		this.jailExitRegistry = jailExitRegistry;
		this.waypointManager  = waypointManager;
		this.settings         = settings;
	}

	@Override
	public Location resolveExit(int jailId) {
		Location perJail = jailExitRegistry.getExit(jailId);
		if (perJail != null) return perJail;

		Location global = jailExitRegistry.getGlobalExit();
		if (global != null) return global;

		String configuredName = settings.getFallbackExitWaypoint();
		if (configuredName != null && !configuredName.isBlank()) {
			Waypoint named = waypointManager.get(configuredName);
			if (named != null) {
				Location namedLocation = named.getLocation();
				if (namedLocation != null) return namedLocation;
			}
		}

		for (Waypoint waypoint : waypointManager.getWaypoints().values()) {
			if (waypoint == null) continue;
			Location anyLocation = waypoint.getLocation();
			if (anyLocation != null) return anyLocation;
		}

		// Last resort: release on the spot — no teleport.
		return null;
	}

	@Override
	public Location resolveFallbackExit() {
		return null; // TDD stub (0.23.2 cnc232-arrest)
	}
}

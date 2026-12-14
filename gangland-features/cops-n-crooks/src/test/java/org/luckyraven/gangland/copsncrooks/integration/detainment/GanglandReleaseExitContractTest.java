package org.luckyraven.gangland.copsncrooks.integration.detainment;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.jail.JailExitRegistry;
import org.luckyraven.gangland.data.teleportation.Waypoint;
import org.luckyraven.gangland.data.teleportation.WaypointLookupContract;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 lane cnc232-arrest (A3): the exit chain without a jail: global exit, then {@code Fallback_Exit_Waypoint}, then
 * any waypoint, else {@code null}. {@code resolveExit(jailId)} is the per-jail exit first, then the same chain.
 */
@DisplayName("GanglandReleaseExitContract - the exit chain with and without a jail")
class GanglandReleaseExitContractTest {

	private final World  world = mock(World.class);

	private JailExitRegistry         registry;
	private WaypointLookupContract   waypoints;
	private DetainmentSettings       settings;
	private GanglandReleaseExitContract contract;
	private final Map<Integer, Waypoint> all = new LinkedHashMap<>();

	@BeforeEach
	void setUp() {
		registry  = new JailExitRegistry();
		waypoints = mock(WaypointLookupContract.class);
		settings  = mock(DetainmentSettings.class);
		when(waypoints.getWaypoints()).thenReturn(all);
		contract = new GanglandReleaseExitContract(registry, waypoints, settings);
	}

	private Location at(double x) {
		return new Location(world, x, 64, 0);
	}

	private Waypoint waypoint(Location location) {
		Waypoint waypoint = mock(Waypoint.class);
		when(waypoint.getLocation()).thenReturn(location);
		return waypoint;
	}

	@Test
	@DisplayName("the global exit comes first")
	void fallback_globalExitFirst() {
		Location global = at(1);
		registry.setGlobalExit(global);
		when(settings.getFallbackExitWaypoint()).thenReturn("Spawn");
		Waypoint spawn = waypoint(at(2));
		when(waypoints.get("Spawn")).thenReturn(spawn);

		assertEquals(global, contract.resolveFallbackExit());
	}

	@Test
	@DisplayName("no global exit: the configured fallback waypoint")
	void fallback_configuredWaypoint() {
		Location named = at(2);
		Waypoint spawn = waypoint(named);
		Waypoint other = waypoint(at(3));
		when(settings.getFallbackExitWaypoint()).thenReturn("Spawn");
		when(waypoints.get("Spawn")).thenReturn(spawn);
		all.put(1, other);

		assertEquals(named, contract.resolveFallbackExit());
	}

	@Test
	@DisplayName("no global exit and no configured waypoint: the first waypoint that has a location")
	void fallback_anyWaypoint() {
		Location any = at(3);
		when(settings.getFallbackExitWaypoint()).thenReturn("");
		Waypoint noLocation = waypoint(null);
		Waypoint withOne    = waypoint(any);
		all.put(1, null);
		all.put(2, noLocation);
		all.put(3, withOne);

		assertEquals(any, contract.resolveFallbackExit());
	}

	@Test
	@DisplayName("nothing at all: null, so the pipeline uses the world spawn")
	void fallback_nothing_isNull() {
		when(settings.getFallbackExitWaypoint()).thenReturn(null);

		assertNull(contract.resolveFallbackExit());
	}

	@Test
	@DisplayName("a jail's own exit beats the chain; a jail without one gets the chain (guard)")
	void resolveExit_perJailFirst_thenTheChain() {
		Location own    = at(9);
		Location global = at(1);
		registry.setExit(5, own);
		registry.setGlobalExit(global);

		assertEquals(own, contract.resolveExit(5));
		assertEquals(global, contract.resolveExit(6));
	}
}

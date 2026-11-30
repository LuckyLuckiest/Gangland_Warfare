package org.luckyraven.gangland.copsncrooks.jail;

import org.bukkit.Location;
import org.bukkit.World;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;
import org.luckyraven.gangland.copsncrooks.place.AdminRegionRegistry;
import org.luckyraven.keystone.persistence.repository.IRepository;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Shared wiring of the 0.22.0 jail tests: the shipped {@code Jail} settings built through the record constructors (so
 * no test depends on {@code JailSettings.DEFAULT}), and real volumes over a real {@link AdminRegionRegistry} with a
 * mocked repository and one world named {@code world}.
 */
@SuppressWarnings("unchecked")
public final class JailTestSupport {

	public final World                world   = mock(World.class);
	public final AdminRegionRegistry  regions = new AdminRegionRegistry(mock(IRepository.class));
	public final JailVolumes          volumes = new JailVolumes(regions);

	public JailTestSupport() {
		when(world.getName()).thenReturn("world");
	}

	/** The values {@code jail.yml} ships. */
	public static JailSettings shipped() {
		return settings(false, 5, 0.5, 1000L);
	}

	/** Shipped values except the three knobs most tests turn. */
	public static JailSettings settings(boolean blindInJail, int secondsPerBlock, double maxShare, long paceMillis) {
		return new JailSettings(true, blindInJail,
		                        new JailSettings.Quarry(true, secondsPerBlock, maxShare, paceMillis,
		                                                List.of("STONE", "COBBLESTONE", "ANDESITE", "DIORITE",
		                                                        "GRANITE")),
		                        new JailSettings.Commissary(true, List.of(
				                        new JailSettings.Commissary.Item("Bread", "BREAD", 1, 50.0),
				                        new JailSettings.Commissary.Item("Apple", "APPLE", 1, 30.0),
				                        new JailSettings.Commissary.Item("Cooked_Beef", "COOKED_BEEF", 1, 120.0))),
		                        new JailSettings.Yard(true));
	}

	public Location at(double x, double y, double z) {
		return new Location(world, x, y, z);
	}
}

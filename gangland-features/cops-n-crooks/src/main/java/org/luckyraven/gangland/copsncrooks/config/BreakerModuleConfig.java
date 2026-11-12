package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.place.AdminRegionRegistry;
import org.luckyraven.gangland.copsncrooks.place.SetupPointRegistry;
import org.luckyraven.gangland.copsncrooks.place.breaker.BreakerService;
import org.luckyraven.gangland.copsncrooks.place.breaker.BreakerSettings;
import org.luckyraven.gangland.copsncrooks.wanted.evasion.ChaseArcs;
import org.luckyraven.gangland.copsncrooks.world.TempBlocks;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Phase;
import org.luckyraven.keystone.persistence.FileManager;

/** 0.22.0 lane breakers (SPEC-0.22.0 section 13): the breaker settings and service beans. */
@Configuration(phase = Phase.CONFIG)
public class BreakerModuleConfig {

	/** Live {@code Breakers} settings read from {@code copsncrooks/breakers.yml}. */
	@Bean
	public BreakerSettings.Source breakerSettings(FileManager fileManager) {
		// TDD stub: the lane's config chunk reads the file.
		return () -> BreakerSettings.DEFAULT;
	}

	/** The breaker service over the registries, the temp blocks and the live cops (read-only). */
	@Bean
	public BreakerService breakerService(JavaPlugin plugin, AdminRegionRegistry regions, SetupPointRegistry points,
	                                     TempBlocks tempBlocks, CopManager copManager,
	                                     BreakerSettings.Source settings, ChaseArcs arcs) {
		// TDD stub: the lane's config chunk wires the live cops, the air data and the Slowness type.
		return new BreakerService(plugin, regions, points, tempBlocks, () -> null, settings, arcs, () -> null,
		                          () -> null);
	}
}

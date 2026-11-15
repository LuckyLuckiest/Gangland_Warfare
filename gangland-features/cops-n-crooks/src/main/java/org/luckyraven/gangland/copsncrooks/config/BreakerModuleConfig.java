package org.luckyraven.gangland.copsncrooks.config;

import com.cryptomorin.xseries.XPotion;
import org.bukkit.Bukkit;
import org.bukkit.Material;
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
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.exception.PluginException;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.FileHandlerReader;

import java.io.IOException;
import java.util.Objects;

/** 0.22.0 lane breakers (SPEC-0.22.0 section 13): the breaker settings and service beans. */
@Configuration(phase = Phase.CONFIG)
public class BreakerModuleConfig {

	private static final String FILE_NAME = "breakers";

	/** Live {@code Breakers} settings read from {@code copsncrooks/breakers.yml}. */
	@Bean
	public BreakerSettings.Source breakerSettings(FileManager fileManager) {
		FileHandler handler;

		try {
			fileManager.checkFileLoaded(FILE_NAME);
			handler = Objects.requireNonNull(fileManager.getFile(FILE_NAME));
		} catch (IOException exception) {
			throw new PluginException(exception);
		}

		return BreakerSettings.Source.reading(() -> FileHandlerReader.read(handler, new ConfigReport()));
	}

	/** The breaker service over the registries, the temp blocks and the live cops (read-only). */
	@Bean
	public BreakerService breakerService(JavaPlugin plugin, AdminRegionRegistry regions, SetupPointRegistry points,
	                                     @Qualifier("tempBlocks") TempBlocks tempBlocks, CopManager copManager,
	                                     BreakerSettings.Source settings, ChaseArcs arcs) {
		return new BreakerService(plugin, regions, points, tempBlocks, copManager::liveCops, settings, arcs,
		                          () -> Bukkit.createBlockData(Material.AIR),
		                          () -> XPotion.SLOWNESS.getPotionEffectType());
	}
}

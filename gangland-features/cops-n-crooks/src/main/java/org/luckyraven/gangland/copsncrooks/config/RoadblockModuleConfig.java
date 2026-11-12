package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadFinder;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockService;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.world.TempBlocks;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;
import org.luckyraven.keystone.persistence.FileManager;

/**
 * 0.22.0 lane roadblocks: the settings loader, the {@link RoadblockService} and the cop resolver that makes its staff
 * real cops. Self-registered at the end of {@code CopsNCrooksModule.configure} (D-22-65).
 *
 * @since 0.22.0
 */
@Configuration
public class RoadblockModuleConfig {

	private final JavaPlugin          plugin;
	private final DependencyContainer container;

	public RoadblockModuleConfig(JavaPlugin plugin, DependencyContainer container) {
		this.plugin    = plugin;
		this.container = container;
	}

	@Bean
	public RoadblockSettings.Loader roadblockSettingsLoader(JavaPlugin plugin, FileManager fileManager) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Bean
	public RoadblockService roadblockService(RoadblockSettings.Loader settings, TempBlocks tempBlocks,
	                                         CopSpawnManager spawner, NpcMarkManager markManager,
	                                         @Qualifier("online") UserManager<Player> users) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Registers the staff cops with the cop manager ({@code addCopResolver(service::staffCopOf)}). */
	@PostConstruct
	public void installRoadblocks() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/**
	 * The live {@link RoadFinder.Terrain} over a world: a cell in an unloaded chunk reads as nothing (never forces a
	 * load, Q-ROAD-7), material names are XMaterial names.
	 */
	static RoadFinder.Terrain terrainOf(World world) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The block data of an XMaterial name, or {@code null} for a name the server does not know (Q-ROAD-6). */
	static BlockData blockData(String name) {
		throw new UnsupportedOperationException("TDD stub");
	}
}

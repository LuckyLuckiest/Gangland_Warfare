package org.luckyraven.gangland.copsncrooks.config;

import com.cryptomorin.xseries.XMaterial;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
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

import java.util.Locale;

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
		RoadblockSettings.Loader loader = new RoadblockSettings.Loader(plugin, fileManager);
		fileManager.registerInitializer(loader);
		fileManager.initializeAll();
		return loader;
	}

	@Bean
	public RoadblockService roadblockService(RoadblockSettings.Loader settings, @Qualifier("tempBlocks") TempBlocks tempBlocks,
	                                         CopSpawnManager spawner, NpcMarkManager markManager,
	                                         @Qualifier("online") UserManager<Player> users) {
		return new RoadblockService(plugin, settings::get, tempBlocks, spawner, markManager,
		                            DisguiseModuleConfig.levelOf(users), RoadblockModuleConfig::blockData,
		                            RoadblockModuleConfig::terrainOf, System::currentTimeMillis);
	}

	/** Registers the staff cops with the cop manager ({@code addCopResolver(service::staffCopOf)}). */
	@PostConstruct
	public void installRoadblocks() {
		CopManager       copManager = container.getInstance(CopManager.class);
		RoadblockService service    = container.getInstance(RoadblockService.class);
		CopRadio         radio      = container.getInstance(CopRadio.class);
		copManager.addCopResolver(service::staffCopOf);
		service.setCeaseFire(id -> {
			CopGroup group = copManager.groupOf(id);
			return group != null && (group.isCeaseFire() || group.isStandoff(radio.now()));
		});
	}

	/**
	 * The live {@link RoadFinder.Terrain} over a world: a cell in an unloaded chunk reads as nothing (never forces a
	 * load, Q-ROAD-7), material names are XMaterial names.
	 */
	static RoadFinder.Terrain terrainOf(World world) {
		return new RoadFinder.Terrain() {

			@Override
			public String material(int x, int y, int z) {
				Block block = loadedBlock(world, x, y, z);
				return block == null ? "AIR" : XMaterial.matchXMaterial(block.getType()).name();
			}

			@Override
			public boolean solid(int x, int y, int z) {
				Block block = loadedBlock(world, x, y, z);
				return block != null && block.getType().isSolid();
			}

			@Override
			public boolean air(int x, int y, int z) {
				Block block = loadedBlock(world, x, y, z);
				return block == null || block.getType().isAir();
			}
		};
	}

	/** The block of the cell, or {@code null} when its chunk is not loaded: the lookup never forces a chunk load. */
	private static @Nullable Block loadedBlock(World world, int x, int y, int z) {
		if (!world.isChunkLoaded(x >> 4, z >> 4)) {
			return null;
		}
		return world.getBlockAt(x, y, z);
	}

	/**
	 * The block data of an XMaterial name, or {@code null} for a name the server does not know (Q-ROAD-6) or an
	 * item-only material such as STRING, which has no block data and would make {@code createBlockData} throw.
	 */
	static BlockData blockData(String name) {
		return XMaterial.matchXMaterial(name.toUpperCase(Locale.ROOT))
		                .map(XMaterial::parseMaterial)
		                .filter(Material::isBlock)
		                .map(Bukkit::createBlockData)
		                .orElse(null);
	}
}

package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.database.TempBlockRepository;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockService;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.place.AdminRegionRegistry;
import org.luckyraven.gangland.copsncrooks.place.SetupPointRegistry;
import org.luckyraven.gangland.copsncrooks.place.breaker.BreakerService;
import org.luckyraven.gangland.copsncrooks.wanted.evasion.ChaseArcs;
import org.luckyraven.gangland.copsncrooks.world.TempBlockService;
import org.luckyraven.gangland.copsncrooks.world.TempBlocks;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.keystone.bean.BeanFactory;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * T-1022 (acc-fix r1): {@code TempBlockService} implements {@code TempBlocks} and the {@code tempBlocks()} view bean is
 * a second {@code TempBlocks}, so an unqualified {@code TempBlocks} {@code @Bean} parameter sees two candidates and the
 * real {@link BeanFactory} throws, aborting the core onEnable. Runs the real factory against the real configs.
 */
@DisplayName("TempBlocks bean graph - real BeanFactory wiring (T-1022)")
class TempBlocksBeanGraphTest {

	private DependencyContainer container;
	private BeanFactory         factory;
	private MockedStatic<Bukkit> bukkit;

	@BeforeEach
	void setUp() {
		bukkit = mockStatic(Bukkit.class);
		bukkit.when(Bukkit::getScheduler).thenReturn(mock(BukkitScheduler.class));
		container = new DependencyContainer();
		JavaPlugin plugin = mock(JavaPlugin.class, RETURNS_DEEP_STUBS);
		PluginDescriptionFile description = mock(PluginDescriptionFile.class);
		when(description.getVersion()).thenReturn("test");
		when(plugin.getDescription()).thenReturn(description);
		factory = new BeanFactory(container, plugin, key -> false);

		container.registerInstance(JavaPlugin.class, plugin);
		container.registerInstance(DependencyContainer.class, container);
		container.registerInstance(TempBlockRepository.class, mock(TempBlockRepository.class));
		FileManager fileManager = mock(FileManager.class);
		FileHandler handler = mock(FileHandler.class);
		when(fileManager.getFile("breakers")).thenReturn(handler);
		when(fileManager.getFile("roadblocks")).thenReturn(handler);
		container.registerInstance(FileManager.class, fileManager);
		container.registerInstance(CopSpawnManager.class, mock(CopSpawnManager.class));
		container.registerInstance(NpcMarkManager.class, mock(NpcMarkManager.class));
		container.registerInstance(CopManager.class, mock(CopManager.class));
		container.registerInstance(CopRadio.class, mock(CopRadio.class));
		container.registerInstance(AdminRegionRegistry.class, mock(AdminRegionRegistry.class));
		container.registerInstance(SetupPointRegistry.class, mock(SetupPointRegistry.class));
		container.registerInstance(ChaseArcs.class, mock(ChaseArcs.class));
		container.registerInstance("online", UserManager.class, mock(UserManager.class));
		container.registerInstance("offline", UserManager.class, mock(UserManager.class));

		factory.registerConfiguration(TempBlocksModuleConfig.class);
		factory.registerConfiguration(RoadblockModuleConfig.class);
		factory.registerConfiguration(BreakerModuleConfig.class);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	@Test
	@DisplayName("roadblockService and breakerService resolve TempBlocks through the real factory")
	void roadblockAndBreakerResolveTempBlocks() {
		assertDoesNotThrow(() -> factory.instantiate());

		assertNotNull(container.getInstance(RoadblockService.class));
		assertNotNull(container.getInstance(BreakerService.class));
		assertNotNull(container.getInstance(TempBlockService.class));
	}
}

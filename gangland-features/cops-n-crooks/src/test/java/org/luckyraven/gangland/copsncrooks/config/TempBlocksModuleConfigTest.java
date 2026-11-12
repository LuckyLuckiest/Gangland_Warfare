package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.Server;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.database.TempBlockRepository;
import org.luckyraven.gangland.copsncrooks.world.TempBlockService;
import org.luckyraven.gangland.copsncrooks.world.TempBlocks;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.bukkit.block.Block;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Lane tempblocks: {@link TempBlocksModuleConfig}. A repository without its data supplier, or a missing restore task,
 * would silently lose the "always comes back" promise with every service test green.
 */
@DisplayName("TempBlocksModuleConfig - bean, TempBlocks view, sync restore task")
class TempBlocksModuleConfigTest {

	private JavaPlugin          plugin;
	private DependencyContainer container;
	private TempBlockRepository repository;
	private BukkitScheduler     scheduler;
	private TempBlocksModuleConfig config;

	@BeforeEach
	void setUp() {
		plugin     = mock(JavaPlugin.class);
		container  = mock(DependencyContainer.class);
		repository = mock(TempBlockRepository.class);
		scheduler  = mock(BukkitScheduler.class);
		Server server = mock(Server.class);
		when(plugin.getServer()).thenReturn(server);
		when(server.getScheduler()).thenReturn(scheduler);
		when(scheduler.runTaskTimer(any(JavaPlugin.class), any(Runnable.class), anyLong(), anyLong()))
				.thenReturn(mock(BukkitTask.class));
		config = new TempBlocksModuleConfig(plugin, container);
	}


	@Test
	@DisplayName("the service bean wires the repository data supplier (autosave and shutdown see the live rows)")
	void tempBlockServiceWiresTheDataSupplier() {
		TempBlockService service = config.tempBlockService(repository);

		assertTrue(service != null);
		verify(repository).setDataSupplier(any());
	}

	@Test
	@DisplayName("M2: the TempBlocks view is not a lifecycle bean, so the service is initialised once at boot, not twice")
	void tempBlocksViewIsNotALifecycleBean() {
		TempBlockService service = config.tempBlockService(repository);

		TempBlocks view = config.tempBlocks(service);

		assertNotNull(view);
		assertFalse(view instanceof BeanLifecycle, "the same instance registered as two beans gets onInitialize twice");
	}

	@Test
	@DisplayName("the TempBlocks view still delegates to the service")
	void tempBlocksViewDelegates() {
		TempBlockService service = mock(TempBlockService.class);
		Block            block   = mock(Block.class);
		when(service.isTemporary(block)).thenReturn(true);

		assertTrue(config.tempBlocks(service).isTemporary(block));
	}

	@Test
	@DisplayName("startRestoreTask schedules the synchronous 20-tick task and never an async one")
	@SuppressWarnings("deprecation")
	void startRestoreTask_isSyncEveryTwentyTicks() {
		TempBlockService service = config.tempBlockService(repository);
		when(container.getInstance(TempBlockService.class)).thenReturn(service);

		config.startRestoreTask();

		verify(scheduler).runTaskTimer(eq(plugin), any(Runnable.class), eq(20L), eq(20L));
		verify(scheduler, never()).runTaskTimerAsynchronously(any(JavaPlugin.class), any(Runnable.class), anyLong(),
		                                                      anyLong());
	}
}

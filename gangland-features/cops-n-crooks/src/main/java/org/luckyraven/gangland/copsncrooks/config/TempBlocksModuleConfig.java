package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.database.TempBlockRepository;
import org.luckyraven.gangland.copsncrooks.world.TempBlockService;
import org.luckyraven.gangland.copsncrooks.world.TempBlockSet;
import org.luckyraven.gangland.copsncrooks.world.TempBlocks;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;

import java.util.Map;

/**
 * 0.22.0 lane tempblocks: the temporary-block engine bean, its {@link TempBlocks} view and the 20-tick sync restore
 * task.
 */
@Configuration
public class TempBlocksModuleConfig {

	private final JavaPlugin          plugin;
	private final DependencyContainer container;

	public TempBlocksModuleConfig(JavaPlugin plugin, DependencyContainer container) {
		this.plugin    = plugin;
		this.container = container;
	}

	@Bean
	public TempBlockService tempBlockService(TempBlockRepository repository) {
		TempBlockService service = new TempBlockService(repository, System::currentTimeMillis);
		repository.setDataSupplier(service::rows);
		return service;
	}

	/** A view over the service, not the service itself: registering the same instance twice would init it twice (M2). */
	@Bean
	public TempBlocks tempBlocks(TempBlockService service) {
		return new TempBlocks() {

			@Override
			public TempBlockSet place(String owner, Map<Location, BlockData> changes, long restoreAfterMillis) {
				return service.place(owner, changes, restoreAfterMillis);
			}

			@Override
			public void restore(TempBlockSet set) {
				service.restore(set);
			}

			@Override
			public boolean isTemporary(Block block) {
				return service.isTemporary(block);
			}
		};
	}

	/** Starts the synchronous 20-tick restore task on the service the container owns. */
	@PostConstruct
	public void startRestoreTask() {
		container.getInstance(TempBlockService.class).startTask(plugin);
	}
}

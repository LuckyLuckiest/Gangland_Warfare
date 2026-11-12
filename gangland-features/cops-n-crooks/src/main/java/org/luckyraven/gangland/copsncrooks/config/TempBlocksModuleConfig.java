package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.database.TempBlockRepository;
import org.luckyraven.gangland.copsncrooks.world.TempBlockService;
import org.luckyraven.gangland.copsncrooks.world.TempBlocks;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;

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

	@Bean
	public TempBlocks tempBlocks(TempBlockService service) {
		return service;
	}

	/** Starts the synchronous 20-tick restore task on the service the container owns. */
	@PostConstruct
	public void startRestoreTask() {
		container.getInstance(TempBlockService.class).startTask(plugin);
	}
}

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
 * task. TDD skeleton: the beans are not wired yet.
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
		throw new UnsupportedOperationException("TDD stub");
	}

	@Bean
	public TempBlocks tempBlocks(TempBlockService service) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@PostConstruct
	public void startRestoreTask() {
		throw new UnsupportedOperationException("TDD stub");
	}
}

package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.cars.PoliceCarUnits;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopLoader;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;

/** 0.23.1 police cars: the {@link PoliceCarUnits} bean and the hooks that feed it (AI tick) and stop it (shutdown). TDD skeleton. */
@Configuration
public class PoliceCarModuleConfig {

	private final JavaPlugin          plugin;
	private final DependencyContainer container;

	public PoliceCarModuleConfig(JavaPlugin plugin, DependencyContainer container) {
		this.plugin    = plugin;
		this.container = container;
	}

	@Bean
	public PoliceCarUnits policeCarUnits(CopLoader copLoader, CopManager copManager, CopSpawnManager copSpawnManager,
	                                     @Qualifier("online") UserManager<Player> users) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@PostConstruct
	public void installPoliceCars() {
		throw new UnsupportedOperationException("TDD stub");
	}
}

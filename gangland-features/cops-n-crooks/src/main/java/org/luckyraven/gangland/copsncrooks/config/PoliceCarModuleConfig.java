package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.cars.PoliceCarUnits;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopLoader;
import org.luckyraven.gangland.copsncrooks.npc.police.k9.K9Controller;
import org.luckyraven.gangland.copsncrooks.npc.police.mounted.MountedUnits;
import org.luckyraven.gangland.copsncrooks.npc.police.perception.CopPerception;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.vehicle.NpcCars;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;

/** 0.23.1 police cars: the {@link PoliceCarUnits} bean and the hooks that feed it (AI tick) and stop it (shutdown). */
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
	                                     @Qualifier("online") UserManager<Player> users,
	                                     CopPerception perception) {
		// Every lookup below runs per call, never at build time, so a bean registered later is still found.
		return new PoliceCarUnits(plugin, copLoader::getLoadedProvider, copManager, copSpawnManager,
		                          OverwatchModuleConfig.levelOf(users), System::currentTimeMillis,
		                          () -> container.getAllInstances(NpcCars.class).stream().findFirst(),
		                          this::isK9Handler,
		                          cop -> container.hasInstance(MountedUnits.class) &&
		                                 container.getInstance(MountedUnits.class).holds(cop),
		                          (cop, player) -> perception.acquires(cop, player, copLoader.getLoadedProvider()
		                                                                                    .getVisibilityCheckDistance()));
	}

	/** C-77: resolved per call, so a container without the K9 bean means nobody handles a dog. */
	private boolean isK9Handler(CopNpc cop) {
		return container.hasInstance(K9Controller.class) && container.getInstance(K9Controller.class).isHandler(cop);
	}

	@PostConstruct
	public void installPoliceCars() {
		PoliceCarUnits units   = container.getInstance(PoliceCarUnits.class);
		CopManager     manager = container.getInstance(CopManager.class);

		manager.addAiTickHook(units::tick);
		manager.addShutdownHook(units::endAll);
		units.start();
	}

}

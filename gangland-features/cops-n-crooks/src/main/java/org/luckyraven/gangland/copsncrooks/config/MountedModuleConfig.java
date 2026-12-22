package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopLoader;
import org.luckyraven.gangland.copsncrooks.npc.police.k9.K9Controller;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.mounted.MountedUnits;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.crime.CrimeService;
import org.luckyraven.gangland.turf.manager.TurfManager;
import org.luckyraven.gangland.vehicle.NpcCars;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;

/** 0.23.0 mounted: the {@link MountedUnits} bean and the hooks that feed it (AI tick, cop attacked) and stop it (shutdown). */
@Configuration
public class MountedModuleConfig {

	private final JavaPlugin          plugin;
	private final DependencyContainer container;

	public MountedModuleConfig(JavaPlugin plugin, DependencyContainer container) {
		this.plugin    = plugin;
		this.container = container;
	}

	@Bean
	public MountedUnits mountedUnits(CopLoader copLoader, CopManager copManager, CopSpawnManager copSpawnManager,
	                                 CrimeService crimeService, TurfManager turfs,
	                                 @Qualifier("online") UserManager<Player> users) {
		return new MountedUnits(plugin, copLoader::getLoadedProvider, copManager, copSpawnManager, crimeService,
		                        OverwatchModuleConfig.levelOf(users), location -> turfs.findAt(location) != null,
		                        System::currentTimeMillis, this::isK9Handler, this::drivesGadgetCar);
	}

	/** C-77: resolved per call, so a container without the K9 bean means nobody handles a dog. */
	private boolean isK9Handler(CopNpc cop) {
		return container.hasInstance(K9Controller.class) && container.getInstance(K9Controller.class).isHandler(cop);
	}

	/** The player sits in a car of the gadget module; looked up per call, so without that module nobody does. */
	boolean drivesGadgetCar(Player player) {
		Entity vehicle = player.getVehicle();
		return vehicle != null && container.getAllInstances(NpcCars.class).stream().findFirst()
		                                   .flatMap(cars -> cars.factsOf(vehicle)).isPresent();
	}

	@PostConstruct
	public void installMounted() {
		MountedUnits mounted = container.getInstance(MountedUnits.class);
		CopManager   manager = container.getInstance(CopManager.class);
		manager.addAiTickHook(mounted::tick);
		manager.addShutdownHook(mounted::endAll);
		manager.addCopAttackedHook(mounted::onRiderHit);
		mounted.start();
	}
}

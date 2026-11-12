package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.civilians.npc.combat.DownedTargetFilter;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopLoader;
import org.luckyraven.gangland.copsncrooks.npc.police.k9.K9Controller;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;

/** 0.23.0 k9-bind: the K9 controller bean and the hooks that feed it (AI tick), stop it (shutdown) and name its dog a police unit. */
@Configuration
public class K9ModuleConfig {

	private final JavaPlugin          plugin;
	private final DependencyContainer container;

	public K9ModuleConfig(JavaPlugin plugin, DependencyContainer container) {
		this.plugin    = plugin;
		this.container = container;
	}

	@Bean
	public K9Controller k9Controller(CopLoader copLoader, CopManager copManager, CopSpawnManager copSpawnManager,
	                                 CopRadio copRadio, NpcMarkManager marks, DownedTargetFilter downed,
	                                 @Qualifier("online") UserManager<Player> users) {
		return new K9Controller(plugin, copLoader::getLoadedProvider, copManager, copSpawnManager, copRadio, marks,
		                        downed, OverwatchModuleConfig.levelOf(users), System::currentTimeMillis);
	}

	@PostConstruct
	public void installK9() {
		K9Controller k9      = container.getInstance(K9Controller.class);
		CopManager   manager = container.getInstance(CopManager.class);
		manager.addAiTickHook(k9::tick);
		manager.addShutdownHook(k9::endAll);
		manager.addPoliceUnit(k9::isDog);
		k9.start();
	}
}

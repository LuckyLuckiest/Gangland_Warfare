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
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;

/** TDD skeleton (0.23.0 k9-bind): the K9 controller bean and its hooks. */
public class K9ModuleConfig {

	private final JavaPlugin          plugin;
	private final DependencyContainer container;

	public K9ModuleConfig(JavaPlugin plugin, DependencyContainer container) {
		this.plugin    = plugin;
		this.container = container;
	}

	public K9Controller k9Controller(CopLoader copLoader, CopManager copManager, CopSpawnManager copSpawnManager,
	                                 CopRadio copRadio, NpcMarkManager marks, DownedTargetFilter downed,
	                                 UserManager<Player> users) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public void installK9() {
		throw new UnsupportedOperationException("TDD stub");
	}
}

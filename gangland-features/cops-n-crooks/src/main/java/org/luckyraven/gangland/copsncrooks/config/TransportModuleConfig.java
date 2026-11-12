package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Phase;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;

/** 0.22.0 lane transport (SPEC-0.22.0 section 15): its beans live here (the lane fills it in). */
@Configuration(phase = Phase.CONFIG)
public class TransportModuleConfig {

	private final JavaPlugin          plugin;
	private final DependencyContainer container;

	public TransportModuleConfig(JavaPlugin plugin, DependencyContainer container) {
		this.plugin    = plugin;
		this.container = container;
	}

	/** Hands the transport service to the transit service and registers the leg cops with the cop manager. */
	public void installTransport() {
	}
}

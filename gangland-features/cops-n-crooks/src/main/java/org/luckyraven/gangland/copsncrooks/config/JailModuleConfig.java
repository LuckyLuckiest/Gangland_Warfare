package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.sentence.SentenceService;
import org.luckyraven.gangland.copsncrooks.jail.JailConfigLoader;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.commissary.CommissaryView;
import org.luckyraven.gangland.copsncrooks.jail.quarry.QuarryService;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;
import org.luckyraven.gangland.copsncrooks.place.AdminRegionRegistry;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Phase;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.persistence.FileManager;

/**
 * 0.22.0 lane jail (SPEC-0.22.0 section 6): the playable-jail beans and the two seams it installs
 * ({@code DetainmentService#setBlindInJail}, {@code PaperworkView#setCommissary}). TDD skeleton: the bodies arrive
 * with the green chunks.
 */
@Configuration(phase = Phase.CONFIG)
public class JailModuleConfig {

	private final JavaPlugin          plugin;
	private final DependencyContainer container;

	public JailModuleConfig(JavaPlugin plugin, DependencyContainer container) {
		this.plugin    = plugin;
		this.container = container;
	}

	/** {@code copsncrooks/jail.yml}, registered with the file manager and read once at bean time. */
	@Bean
	public JailConfigLoader jailConfigLoader(FileManager fileManager) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** {@code copsncrooks/jail_messages.yml} (and {@code _es}). */
	@Bean
	public JailMessages jailMessages(FileManager fileManager) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Bean
	public JailVolumes jailVolumes(AdminRegionRegistry regions) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Reads {@code Jail.Quarry} live on every credit. */
	@Bean
	public QuarryService quarryService(SentenceService sentences, JailConfigLoader config) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Bean
	public CommissaryView commissaryView(InventoryService inventoryService, DetainmentEconomyContract economy,
	                                     JailConfigLoader config, JailMessages messages) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Installs the live Blind_In_Jail switch into the detainment service and the commissary into the paperwork menu. */
	@PostConstruct
	public void installJail() {
		throw new UnsupportedOperationException("TDD stub");
	}
}

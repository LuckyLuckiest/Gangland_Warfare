package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.breakfree.Lockpicks;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkView;
import org.luckyraven.gangland.copsncrooks.detainment.sentence.SentenceService;
import org.luckyraven.gangland.copsncrooks.jail.JailConfigLoader;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.breakout.JailbreakService;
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
 * ({@code DetainmentService#setBlindInJail}, {@code PaperworkView#setCommissary}).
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
		JailConfigLoader loader = new JailConfigLoader(plugin, fileManager);
		fileManager.registerInitializer(loader);
		fileManager.initializeAll();
		return loader;
	}

	/** {@code copsncrooks/jail_messages.yml} (and {@code _es}). */
	@Bean
	public JailMessages jailMessages(FileManager fileManager) {
		JailMessages messages = new JailMessages(fileManager);
		fileManager.registerInitializer(messages);
		return messages;
	}

	@Bean
	public JailVolumes jailVolumes(AdminRegionRegistry regions) {
		return new JailVolumes(regions);
	}

	/** Reads {@code Jail.Quarry} live on every credit. */
	@Bean
	public QuarryService quarryService(SentenceService sentences, JailConfigLoader config) {
		return new QuarryService(sentences, config::get, System::currentTimeMillis);
	}

	/** Reads {@code Jail.Jailbreak} live on every interact. */
	@Bean
	public JailbreakService jailbreakService(JailRegistry jails, JailVolumes volumes, JailConfigLoader config) {
		return new JailbreakService(jails, volumes, config::get, System::currentTimeMillis);
	}

	@Bean
	public CommissaryView commissaryView(InventoryService inventoryService, DetainmentEconomyContract economy,
	                                     JailConfigLoader config, JailMessages messages) {
		return new CommissaryView(plugin, inventoryService, economy, config::get, messages);
	}

	/** Installs the live Blind_In_Jail switch into the detainment service and the commissary into the paperwork menu. */
	@PostConstruct
	public void installJail() {
		JailConfigLoader loader = container.getInstance(JailConfigLoader.class);

		JailRegistry jails   = container.getInstance(JailRegistry.class);
		JailVolumes  volumes = container.getInstance(JailVolumes.class);
		DetainmentService detainment = container.getInstance(DetainmentService.class);

		detainment.setBlindInJail(() -> loader.get().blindInJail());
		// Mirrors QuarryListener.onBreak: quarry active, jail id known (its isJailed check, folded into this one),
		// block in own jail's QUARRY volume, material in the quarry list. Change both together; this is a copy.
		detainment.setQuarryDig((player, block) -> {
			Integer jailId = jails.getJailIdForPlayer(player.getUniqueId());
			return loader.get().quarryActive() && jailId != null
			       && volumes.contains(jailId, JailVolumes.Part.QUARRY, block.getLocation())
			       && loader.get().quarry().materials().contains(block.getType().name());
		});
		// 0.22.0 jailbreak: lambdas on purpose, a method reference on a null bean would throw at install time.
		JailbreakService jailbreak = container.getInstance(JailbreakService.class);
		detainment.setSmuggle((player, item) -> jailbreak.canSmuggle(player, item));
		detainment.setJailbreakWall((player, block) -> jailbreak.isWall(player, block) && Lockpicks.has(player));
		container.getInstance(PaperworkView.class).setCommissary(container.getInstance(CommissaryView.class));
	}
}

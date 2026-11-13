package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.civilians.npc.spawn.CivilianSpawnManager;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.detainment.wanted.WantedClearContract;
import org.luckyraven.gangland.copsncrooks.hunter.HunterCapture;
import org.luckyraven.gangland.copsncrooks.hunter.HunterDispatcher;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSpawnLocator;
import org.luckyraven.gangland.copsncrooks.hunter.LastReported;
import org.luckyraven.gangland.copsncrooks.hunter.license.Contracts;
import org.luckyraven.gangland.copsncrooks.hunter.license.ContractsView;
import org.luckyraven.gangland.copsncrooks.hunter.license.HunterCompass;
import org.luckyraven.gangland.copsncrooks.hunter.license.HunterLicense;
import org.luckyraven.gangland.copsncrooks.hunter.license.LicenseService;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopLoader;
import org.luckyraven.gangland.copsncrooks.wanted.escape.PostEscapeSearch;
import org.luckyraven.gangland.copsncrooks.wanted.report.CopCrimeReports;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.persistence.repository.RepositoryRegistry;

/**
 * 0.22.0 NPC bounty hunters: the beans of the hunter package (settings loader, messages, last-reported tips, spawn
 * locator, dispatcher, capture). Self-registered at the end of {@code CopsNCrooksModule.configure} (D-22-65).
 * Parameters are the ordering edges; the dispatcher's timer starts in its {@code BeanLifecycle.onInitialize}.
 *
 * @since 0.22.0
 */
@Configuration
public class HunterModuleConfig {

	@Bean
	public HunterSettings.Loader hunterSettingsLoader(JavaPlugin plugin, FileManager fileManager) {
		HunterSettings.Loader loader = new HunterSettings.Loader(plugin, fileManager);
		fileManager.registerInitializer(loader);
		fileManager.initializeAll();
		return loader;
	}

	@Bean
	public HunterMessages hunterMessages(FileManager fileManager) {
		HunterMessages messages = new HunterMessages(fileManager);
		fileManager.registerInitializer(messages);
		return messages;
	}

	@Bean
	public LastReported lastReported() {
		return new LastReported(System::currentTimeMillis);
	}

	@Bean
	public HunterSpawnLocator hunterSpawnLocator(HunterSettings.Loader settings, CopLoader copLoader) {
		return HunterSpawnLocator.create(settings::get, () -> {
			CopConfigProvider provider = copLoader.getLoadedProvider();

			// cleared by CopLoader.clear() during a reload, until cops.yml loads again
			if (provider == null) throw new IllegalStateException("cops.yml is not loaded");
			return provider;
		});
	}

	@Bean
	public HunterDispatcher hunterDispatcher(JavaPlugin plugin, HunterSettings.Loader settings,
	                                         LastReported lastReported, WantedClearContract wanted,
	                                         PostEscapeSearch search, DetainmentService detainment,
	                                         @Qualifier("online") UserManager<Player> users,
	                                         HunterSpawnLocator locator, CivilianSpawnManager spawner,
	                                         NpcMarkManager markManager, HunterMessages messages) {
		return new HunterDispatcher(plugin, settings::get, lastReported, wanted, search, detainment, users, locator,
		                            spawner, markManager, messages, HunterDispatcher.Hooks.live());
	}

	@Bean
	public HunterCapture hunterCapture(HunterDispatcher hunters, DetainmentService detainment,
	                                   TransitService transit, CopCrimeReports reports,
	                                   @Qualifier("online") UserManager<Player> users, HunterMessages messages) {
		return new HunterCapture(hunters, detainment, transit, reports, users, messages);
	}

	@Bean
	public LicenseService licenseService(HunterSettings.Loader settings, RepositoryRegistry repositoryRegistry,
	                                     DetainmentEconomyContract economy) {
		IRepository<HunterLicense> repository = repositoryRegistry.getRepository(HunterLicense.class);
		return new LicenseService(() -> settings.get().license(), repository, economy, System::currentTimeMillis);
	}

	@Bean
	public Contracts contracts(HunterSettings.Loader settings, LicenseService licenses,
	                           @Qualifier("online") UserManager<Player> users, GangMembership gangs) {
		return new Contracts(() -> settings.get().license(), licenses, users, gangs, Settings::getBountyTakedownMinimum,
		                     () -> Bukkit.getOnlinePlayers(), System::currentTimeMillis);
	}

	@Bean
	public HunterCompass hunterCompass(JavaPlugin plugin, HunterSettings.Loader settings, Contracts contracts,
	                                   LastReported lastReported, HunterMessages messages) {
		return new HunterCompass(plugin, () -> settings.get().license(), contracts, lastReported, Bukkit::getPlayer,
		                         messages, HunterCompass.live(plugin, messages));
	}

	@Bean
	public ContractsView contractsView(InventoryService inventoryService, Contracts contracts, HunterCompass compass,
	                                   HunterMessages messages) {
		return new ContractsView(inventoryService, contracts, compass, messages);
	}
}

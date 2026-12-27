package org.luckyraven.gangland.copsncrooks.config;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.luckyraven.gangland.GanglandApi;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.inventory.prompt.TextPrompts;
import org.luckyraven.gangland.copsncrooks.combo.KillCombo;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.bail.BailService;
import org.luckyraven.gangland.copsncrooks.detainment.breakfree.BreakFreeService;
import org.luckyraven.gangland.copsncrooks.detainment.bribe.BribeService;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentCostsContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.intake.JailIntakeService;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventory;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventoryService;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.*;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseExitContract;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.sentence.SentenceService;
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.gangland.copsncrooks.detainment.transit.CuffedLine;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.detainment.wanted.WantedClearContract;
import org.luckyraven.gangland.civilians.npc.CivilianNpcRegistry;
import org.luckyraven.gangland.civilians.npc.combat.BartizanNpcWeapons;
import org.luckyraven.gangland.civilians.npc.combat.DownedTargetFilter;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.copsncrooks.hunter.license.CaptureWindows;
import org.luckyraven.gangland.copsncrooks.hunter.license.Contracts;
import org.luckyraven.gangland.copsncrooks.integration.config.GanglandDetainmentMessages;
import org.luckyraven.gangland.copsncrooks.integration.detainment.*;
import org.luckyraven.gangland.copsncrooks.jail.*;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;
import org.luckyraven.gangland.copsncrooks.item.CopsItemVocabulary;
import org.luckyraven.gangland.copsncrooks.item.CopsItems;
import org.luckyraven.keystone.permission.PermissionManager;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadioMessages;
import org.luckyraven.gangland.copsncrooks.npc.police.CopService;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopLoader;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.dispatch.Dispatcher;
import org.luckyraven.gangland.copsncrooks.npc.police.perception.CopPerception;
import org.luckyraven.gangland.copsncrooks.npc.police.handoff.HandoffController;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawner;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CuffLockRegistry;
import org.luckyraven.gangland.copsncrooks.npc.police.targeting.WantedTargetingManager;
import org.luckyraven.gangland.copsncrooks.seam.CopsMoneyDropSource;
import org.luckyraven.gangland.copsncrooks.seam.DefendingOwnTurf;
import org.luckyraven.gangland.copsncrooks.seam.HeatWantedTracker;
import org.luckyraven.gangland.copsncrooks.station.StationRegistry;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChaseConfigLoader;
import org.luckyraven.gangland.copsncrooks.wanted.heat.HeatLedger;
import org.luckyraven.gangland.crime.CrimeService;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.luckyraven.gangland.turf.manager.TurfManager;
import org.luckyraven.gangland.data.economy.GanglandMoneyDropClassifier;
import org.luckyraven.gangland.data.teleportation.WaypointLookupContract;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.core.downed.DownedPlayerRegistry;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.core.wanted.WantedKillTrackers;
import org.luckyraven.keystone.item.ItemParser;
import org.luckyraven.gangland.item.contract.UniqueItemRegistry;
import org.luckyraven.gangland.item.money.MoneyAddon;
import org.luckyraven.gangland.vehicle.NpcCars;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.cooldown.InMemoryCooldownService;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.persistence.repository.RepositoryRegistry;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * CONFIG-phase wiring for cops-n-crooks (NPCs, jails, detainment). Moved from the core {@code CopsAndGadgetsConfig}
 * (T13, module split sprint 2026-09-07); the gadget-only remainder stays in core as {@code GadgetConfig}.
 *
 * <p>Group K (cops NPC base swap): the civilian NPC lifecycle beans this class used to declare
 * ({@code civiliansLoader}, {@code entityMarkManager}, {@code civilianNpcRegistry}, {@code civilianNpcFactory},
 * {@code civilianSpawnManager}, {@code civilianService}) moved to {@code gangland-civilians}'
 * {@code CiviliansModuleConfig} in group H; cops now injects {@link NpcMarkManager}, {@link BartizanNpcWeapons},
 * {@link DownedTargetFilter} and {@link CivilianNpcRegistry} from that module's beans through the shared container
 * (cops declares {@code Depends: [turf, civilians]}) rather than duplicating them here.
 *
 * <p>Highlights:
 * <ul>
 *     <li>{@link CopService} uses a no-arg constructor and a separate {@code initialize} call. The {@code @Bean}
 *     method body invokes that initializer directly so the LIFECYCLE pass doesn't try to call a non-existent
 *     zero-arg {@code initialize()}.</li>
 *     <li>{@code CopManager} takes {@link CivilianNpcRegistry} directly via constructor injection — no circular
 *     dependency or post-construction setter wiring needed.</li>
 * </ul>
 *
 * <p>{@link #installCoreSeams()} installs this module's delegates into the always-present core holder beans (seam 1:
 * {@link GanglandMoneyDropClassifier}; seam 3: {@link WantedKillTrackers}) once every bean above exists. It runs
 * inside {@code BeanFactory.instantiate()}, before {@code GanglandContext.runListenerPhase()} /
 * {@code runCommandPhase()}, so every consumer — listeners, commands, the placeholder bean's lazy reads — sees the
 * installed delegate. Seam 2, {@code BankTiers}, moved to {@code NpcShopsModuleConfig} in {@code gangland-npc-shops}
 * (T-J3, group J) — banker/trader NPCs and the bank tier catalogue left with them. The fourth seam,
 * {@code TurfNpcContracts}, is gone (group I): turf owns its own NPC managers now, so {@code GarrisonDeployListener}
 * injects {@code TurfDefenderDeployer}/{@code TurfPowerupManager} directly instead of going through a cross-module
 * bridge. See documentation/module-loader.md, "Core seams".
 */
@CustomLog
@Configuration
public class CopsNCrooksModuleConfig {

	private final JavaPlugin        plugin;
	private final DependencyContainer container;

	public CopsNCrooksModuleConfig(JavaPlugin plugin, DependencyContainer container) {
		this.plugin = plugin;
		this.container  = container;
	}

	// ---------------------------------------------------------------------------------------------------------------
	// Kill combo + jails + detainment
	// ---------------------------------------------------------------------------------------------------------------

	/** Kill_Counter comes from copsncrooks/wanted.yml (0.15.1); read once, as it was from settings.yml before. */
	@Bean
	public KillCombo killCombo(ChaseConfigLoader chaseConfig) {
		return new KillCombo(plugin, chaseConfig.getKillCombo().killCounter());
	}

	@Bean
	public JailRegistry jailRegistry() {
		return new JailRegistry();
	}

	@Bean
	public JailService jailService(JailRegistry jailRegistry, RepositoryRegistry repositoryRegistry) {
		IRepository<Jail> jailRepository = repositoryRegistry.getRepository(Jail.class);
		return new JailService(jailRegistry, jailRepository);
	}

	@Bean
	public DetainmentRegistry detainmentRegistry(JailRegistry jailRegistry, RepositoryRegistry repositoryRegistry) {
		IRepository<DetainedPlayer> detainmentRepository = repositoryRegistry.getRepository(DetainedPlayer.class);
		return new DetainmentRegistry(detainmentRepository, jailRegistry);
	}

	@Bean
	public DetainmentMessageContract detainmentMessageContract() {
		return new GanglandDetainmentMessages();
	}

	@Bean
	public DetainmentService detainmentService(DetainmentRegistry detainmentRegistry, JailService jailService,
	                                           DetainmentMessageContract detainmentMessages,
	                                           PermissionManager permissionManager, TextPrompts prompts) {
		DetainmentService service = new DetainmentService(plugin, detainmentRegistry, jailService,
		                                                  jailService.getJailRegistry(), detainmentMessages,
		                                                  GanglandApi.FULL_PREFIX);
		// both looked up per call: the gadget module may be absent, and the message bean is built after this one
		service.setCars(() -> container.getAllInstances(NpcCars.class).stream().findFirst(),
		                () -> container.getInstance(WantedMessages.class)
		                               .format(WantedMessages.Key.TAKEN_OUT_OF_CAR, Map.of()));
		service.setBeingCuffed(playerId -> container.getInstance(CuffLockRegistry.class).getOwner(playerId) != null);
		service.setEndQuestion(prompts::cancel);
		// Register the bypass permission so permission plugins (LuckPerms, etc.) can see it.
		permissionManager.addPermission(service.getCommandBypassPermission());
		return service;
	}

	// ---------------------------------------------------------------------------------------------------------------
	// Detainment cuff → jail → bail/bribe/sentence feature wiring
	// ---------------------------------------------------------------------------------------------------------------

	@Bean
	public CuffLockRegistry cuffLockRegistry() {
		return new CuffLockRegistry();
	}

	@Bean
	public JailExitRegistry jailExitRegistry() {
		return new JailExitRegistry();
	}

	@Bean
	public JailExitService jailExitService(JailExitRegistry jailExitRegistry, RepositoryRegistry repositoryRegistry) {
		IRepository<JailExit> repository = repositoryRegistry.getRepository(JailExit.class);
		return new JailExitService(jailExitRegistry, repository);
	}

	/** copsncrooks/detainment.yml (0.15.1, formerly settings.yml Detainment). */
	@Bean
	public DetainmentSettings detainmentSettings(FileManager fileManager, Settings settings) {
		DetainmentSettings detainmentSettings = new DetainmentSettings(fileManager);
		fileManager.registerInitializer(detainmentSettings);
		fileManager.initializeAll();
		return detainmentSettings;
	}

	@Bean
	public DetainmentCostsContract detainmentCostsContract(DetainmentSettings detainmentSettings) {
		return new GanglandDetainmentCosts(detainmentSettings);
	}

	@Bean
	public DetainmentSoundContract detainmentSoundContract(DetainmentSettings detainmentSettings) {
		return new GanglandDetainmentSounds(detainmentSettings);
	}

	@Bean
	public WantedClearContract wantedClearContract(@Qualifier("online") UserManager<Player> userManager) {
		return new GanglandWantedClearContract(userManager);
	}

	@Bean
	public DetainmentEconomyContract detainmentEconomyContract(@Qualifier("online") UserManager<Player> userManager) {
		return new GanglandDetainmentEconomyContract(userManager);
	}

	@Bean
	public ReleaseExitContract releaseExitContract(JailExitRegistry jailExitRegistry, WaypointLookupContract waypointManager,
	                                               DetainmentSettings detainmentSettings) {
		return new GanglandReleaseExitContract(jailExitRegistry, waypointManager, detainmentSettings);
	}

	@Bean
	public MoneyIconProvider moneyIconProvider(MoneyAddon moneyAddon) {
		return new GanglandMoneyIconProvider(moneyAddon);
	}

	@Bean
	public SeizedInventoryService seizedInventoryService(RepositoryRegistry repositoryRegistry,
	                                                     UniqueItemRegistry uniqueItemRegistry) {
		IRepository<SeizedInventory> repository = repositoryRegistry.getRepository(SeizedInventory.class);
		return new GanglandSeizedInventoryService(repository, uniqueItemRegistry);
	}

	@Bean
	public PaperworkItemFactory paperworkItemFactory(DetainmentMessageContract detainmentMessages) {
		return new PaperworkItem(plugin, detainmentMessages);
	}

	@Bean
	public TransitService transitService(DetainmentService detainmentService, DetainmentRegistry detainmentRegistry,
	                                     DetainmentCostsContract costs) {
		return new TransitService(plugin, detainmentService, detainmentRegistry, costs);
	}

	@Bean
	public ReleasePipeline releasePipeline(DetainmentService detainmentService, DetainmentRegistry detainmentRegistry,
	                                       SeizedInventoryService seizedInventoryService,
	                                       TransitService transitService,
	                                       PaperworkItemFactory paperworkItemFactory,
	                                       ReleaseExitContract releaseExitContract,
	                                       KillCombo killCombo, WantedMessages messages) {
		return new ReleasePipeline(detainmentService, detainmentRegistry, seizedInventoryService, transitService,
		                           paperworkItemFactory, releaseExitContract, killCombo, messages);
	}

	@Bean
	public JailIntakeService jailIntakeService(DetainmentService detainmentService,
	                                           DetainmentRegistry detainmentRegistry,
	                                           JailService jailService, JailRegistry jailRegistry,
	                                           SeizedInventoryService seizedInventoryService,
	                                           WantedClearContract wantedClearContract,
	                                           PaperworkItemFactory paperworkItemFactory,
	                                           DetainmentCostsContract costs,
	                                           TransitService transitService,
	                                           DetainmentSoundContract sounds, DetainmentEconomyContract economy,
	                                           ChaseConfigLoader chase, HeatLedger ledger,
	                                           WantedMessages messages, ReleasePipeline releasePipeline) {
		JailIntakeService intake = new JailIntakeService(detainmentService, detainmentRegistry, jailService,
		                                                 jailRegistry, seizedInventoryService, wantedClearContract,
		                                                 paperworkItemFactory, costs, sounds, economy, chase, ledger,
		                                                 messages, releasePipeline);
		// Wire the transit→intake callback here to break the construction cycle
		// (TransitService already exists as a bean; its onCommit is set lazily.)
		transitService.setOnCommit(intake::admit);
		return intake;
	}

	@Bean
	public BribeService bribeService(DetainmentService detainmentService, DetainmentRegistry detainmentRegistry,
	                                 DetainmentCostsContract costs, DetainmentEconomyContract economy,
	                                 WantedClearContract wantedClearContract, ReleasePipeline releasePipeline,
	                                 CuffLockRegistry cuffLockRegistry, DetainmentSoundContract sounds) {
		return new BribeService(detainmentService, detainmentRegistry, costs, economy, wantedClearContract,
		                        releasePipeline, cuffLockRegistry, sounds);
	}

	@Bean
	public BailService bailService(DetainmentService detainmentService, DetainmentRegistry detainmentRegistry,
	                               DetainmentCostsContract costs, DetainmentEconomyContract economy,
	                               ReleasePipeline releasePipeline, DetainmentSoundContract sounds,
	                               DetainmentSettings detainmentSettings) {
		// 0.22.0 bail: the supplier re-reads detainment.yml on every call, so a reload needs no bean rebuild
		return new BailService(detainmentService, detainmentRegistry, costs, economy, releasePipeline, sounds,
		                       detainmentSettings::getFriendBail, new InMemoryCooldownService(), Clock.systemUTC());
	}

	@Bean
	public SentenceService sentenceService(DetainmentRegistry detainmentRegistry, DetainmentService detainmentService,
	                                       ReleasePipeline releasePipeline, DetainmentMessageContract messages,
	                                       DetainmentSoundContract sounds, TransitService transitService,
	                                       BreakFreeService breakFreeService, JailMessages jailMessages) {
		SentenceService service = new SentenceService(plugin, detainmentRegistry, detainmentService, releasePipeline,
		                                              messages, sounds);
		// 0.23.2 way out: one cuffed line for the sentence tick and the detainment move/interact path; null yields the bar
		Function<Player, String> line = p -> breakFreeService.isAttempting(p.getUniqueId()) ? null
		                                     : CuffedLine.text(jailMessages,
		                                                       transitService.timerSecondsLeft(p.getUniqueId()));
		service.setCuffedLine(line);
		detainmentService.setCuffedLine(line);
		service.setBreakFreeAttempt(breakFreeService::isAttempting);
		return service;
	}

	@Bean
	public BreakFreeService breakFreeService(DetainmentService detainmentService, DetainmentCostsContract costs,
	                                         DetainmentMessageContract messages, ReleasePipeline releasePipeline,
	                                         DetainmentSoundContract sounds, CrimeService crimes,
	                                         WantedMessages wantedMessages) {
		return new BreakFreeService(plugin, detainmentService, costs, messages, releasePipeline, sounds, crimes,
		                            wantedMessages, () -> java.util.concurrent.ThreadLocalRandom.current().nextDouble());
	}

	@Bean
	public HandcuffBribeView handcuffBribeView(InventoryService inventoryService, BribeService bribeService,
	                                           DetainmentEconomyContract economy,
	                                           MoneyIconProvider moneyIconProvider,
	                                           DetainmentMessageContract messages) {
		return new HandcuffBribeView(plugin, inventoryService, bribeService, economy, moneyIconProvider, messages);
	}

	@Bean
	public PaperworkView paperworkView(InventoryService inventoryService, DetainmentRegistry detainmentRegistry,
	                                   DetainmentCostsContract costs, DetainmentEconomyContract economy,
	                                   BailService bailService, BribeService bribeService,
	                                   SentenceService sentenceService, MoneyIconProvider moneyIconProvider,
	                                   DetainmentMessageContract messages, WantedMessages wantedMessages,
	                                   JailMessages jailMessages, JailVolumes jailVolumes) {
		PaperworkView view = new PaperworkView(plugin, inventoryService, detainmentRegistry, costs, economy, bailService,
		                                       bribeService, sentenceService, moneyIconProvider, messages, wantedMessages);
		view.setJailMessages(jailMessages);
		view.setHasQuarry(id -> {
			DetainedPlayer detained = detainmentRegistry.getDetainedPlayers().get(id);
			return detained != null && detained.getJailId() != null
			       && jailVolumes.list(detained.getJailId()).contains(JailVolumes.Part.QUARRY);
		});
		return view;
	}

	// ---------------------------------------------------------------------------------------------------------------
	// Cop services
	// ---------------------------------------------------------------------------------------------------------------

	@Bean
	public CopLoader copLoader(ItemParser itemParser,
	                           CopSettings copSettings,
	                           FileManager fileManager) {
		CopLoader loader = new CopLoader(plugin, itemParser, copSettings,
		                                 false, null, fileManager);
		fileManager.registerInitializer(loader);
		fileManager.initializeAll();
		return loader;
	}

	/** Police Scanner and Scanner Map; reads the cop config per call, so a reload is seen on the next item. */
	@Bean
	public CopsItems copsItems(JavaPlugin plugin, CopLoader copLoader) {
		return new CopsItems(plugin, copLoader::getLoadedProvider);
	}

	/** Publishes {@code copsncrooks:} on the ServicesManager; CONFIG runs before the vocabulary install. */
	@Bean
	public CopsItemVocabulary copsItemVocabulary(JavaPlugin plugin, CopsItems items) {
		return CopsItemVocabulary.publish(plugin, items);
	}

	@Bean
	public WantedTargetingManager wantedTargetingManager() {
		return new WantedTargetingManager();
	}

	@Bean
	public CopPerception copPerception() {
		return new CopPerception();
	}

	@Bean
	public CopSpawnManager copSpawnManager(CopLoader copLoader,
	                                       NpcMarkManager markManager,
	                                       BartizanNpcWeapons bartizanNpcWeapons,
	                                       DownedTargetFilter downedTargetFilter,
	                                       RepositoryRegistry repositoryRegistry,
	                                       DetainmentService detainmentService,
	                                       CuffLockRegistry cuffLockRegistry,
	                                       CopPerception copPerception) {
		IRepository<CopSpawner> repo = repositoryRegistry.getRepository(CopSpawner.class);
		CopSpawnManager manager = new CopSpawnManager(plugin, copLoader, markManager, bartizanNpcWeapons,
		                                              downedTargetFilter, repo, detainmentService, cuffLockRegistry);
		manager.setPerception(copPerception);
		return manager;
	}

	@Bean
	public CopRadioMessages copRadioMessages(FileManager fileManager) {
		CopRadioMessages messages = new CopRadioMessages(fileManager);
		fileManager.registerInitializer(messages);
		return messages;
	}

	@Bean
	public CopRadio copRadio(CopLoader copLoader, CopRadioMessages copRadioMessages, PlaceNames placeNames) {
		CopRadio radio = new CopRadio(plugin, copLoader, copRadioMessages);
		radio.setPlaceNames(placeNames);
		return radio;
	}

	@Bean
	public CopManager copManager(CopSpawnManager copSpawnManager,
	                             WantedTargetingManager wantedTargetingManager,
	                             CopLoader copLoader,
	                             NpcMarkManager markManager,
	                             DetainmentService detainmentService,
	                             CivilianNpcRegistry civilianNpcRegistry,
	                             CopRadio copRadio,
	                             Dispatcher dispatcher) {
		return new CopManager(plugin, copSpawnManager, wantedTargetingManager, copLoader, markManager,
		                      detainmentService, civilianNpcRegistry, copRadio, dispatcher);
	}

	/** Station and ETA of each dispatched unit; reads the cop config per call ({@code /glw reload}). */
	@Bean
	public Dispatcher dispatcher(StationRegistry stationRegistry, CopLoader copLoader) {
		return new Dispatcher(stationRegistry, copLoader::getLoadedProvider);
	}

	/** The pursuit hand-off: samples the suspect on every cop AI tick and biases the next dispatch ahead of him. */
	@Bean
	public HandoffController handoffController(CopManager copManager, CopRadio copRadio, CopLoader copLoader) {
		HandoffController controller = new HandoffController(copManager, copRadio, copLoader::getLoadedProvider);
		copManager.addAiTickHook(controller::tick);
		return controller;
	}

	@Bean
	public CopService copService(CopManager copManager, WantedTargetingManager wantedTargetingManager) {
		return new CopService(copManager, wantedTargetingManager);
	}

	// ---------------------------------------------------------------------------------------------------------------
	// 0.22.0 C-72 capture window
	// ---------------------------------------------------------------------------------------------------------------

	@Bean
	public CaptureWindows captureWindows(HunterSettings.Loader settings, Contracts contracts,
	                                     DetainmentService detainmentService, HunterMessages messages) {
		// The window is for servers where the core downing could not leave the target capturable: respawn off, or a
		// downed state a hunter cannot reach (spectator, or flying).
		BooleanSupplier coreCapturable = () -> Settings.isRespawnEnabled()
		                                       && !"spectator".equalsIgnoreCase(Settings.getRespawnGameMode())
		                                       && !Settings.isRespawnGameModeAllowFly();
		return new CaptureWindows(contracts, () -> settings.get().license().captureWindowSeconds(),
		                          System::currentTimeMillis, coreCapturable, new BukkitCaptureStage(detainmentService),
		                          messages);
	}

	@Bean
	public CaptureWindowsTicker captureWindowsTicker(CaptureWindows windows) {
		return new CaptureWindowsTicker(plugin, windows);
	}

	/** The one-second tick of the capture windows; a reload or shutdown ends every window with the postponed death. */
	public static final class CaptureWindowsTicker implements BeanLifecycle {

		private final JavaPlugin     plugin;
		private final CaptureWindows windows;
		private       BukkitTask     task;

		CaptureWindowsTicker(JavaPlugin plugin, CaptureWindows windows) {
			this.plugin  = plugin;
			this.windows = windows;
		}

		@Override
		public void onInitialize(boolean firstLoad) {
			stop();
			task = plugin.getServer().getScheduler().runTaskTimer(plugin, windows::expire, 20L, 20L);
		}

		@Override
		public void onPreClear() {
			stop();
			windows.closeAll(CaptureWindows.Exit.RELOAD);
		}

		@Override
		public void onShutdown() {
			stop();
			windows.closeAll(CaptureWindows.Exit.SHUTDOWN);
		}

		private void stop() {
			if (task == null) {
				return;
			}
			task.cancel();
			task = null;
		}
	}

	/** The Bukkit side of a capture window: where he fell, standing him back up, and the postponed death. */
	static final class BukkitCaptureStage implements CaptureWindows.Stage {

		/** Hearts he stands up with when the core respawn health is out of range. */
		private static final double MIN_HEALTH  = 4.0;

		/** Lethal through the 96% armour cap, yet modest: the core's blood particles scale with the damage. */
		private static final double KILL_DAMAGE = 1000.0;

		private final DetainmentService detainment;
		private final Map<UUID, Location> fell = new HashMap<>();

		BukkitCaptureStage(DetainmentService detainment) {
			this.detainment = detainment;
		}

		/** The registry entry is the window's own; only where he fell is remembered. */
		@Override
		public void freeze(Player target) {
			fell.put(target.getUniqueId(), target.getLocation().clone());
		}

		@Override
		public void standUp(Player target) {
			Location at = fell.remove(target.getUniqueId());

			AttributeInstance max = target.getAttribute(Attribute.GENERIC_MAX_HEALTH);
			double ceiling = max == null ? 20.0 : max.getValue();
			target.setHealth(Math.min(ceiling, Math.max(MIN_HEALTH, Settings.getRespawnHealthAmount())));
			if (at != null && at.getWorld() != null) {
				target.teleport(at);
			}
		}

		@Override
		public void kill(Player target, UUID hunter, CaptureWindows.Exit reason) {
			UUID id = target.getUniqueId();
			fell.remove(id);

			Player killer = Bukkit.getPlayer(hunter);
			if (killer != null) {
				target.damage(KILL_DAMAGE, killer);
			} else {
				target.setLastDamageCause(new EntityDamageEvent(target, EntityDamageEvent.DamageCause.CUSTOM,
				                                                KILL_DAMAGE));
			}
			// a totem or a cancelled hit stopped it and he is still free: the death is owed. A core-downed or core-busted
			// (restrained) target is the core's now; setHealth(0) on him would leave a dead, downed player. A quitter
			// always dies (the credited hit above claims the kill), and his registry entry is dropped after the death.
			if (!target.isDead() && !detainment.isRestrained(target)
			    && (reason == CaptureWindows.Exit.TARGET_QUIT || !DownedPlayerRegistry.isDowned(id))) {
				target.setHealth(0.0);
			}
			if (reason == CaptureWindows.Exit.TARGET_QUIT) {
				DownedPlayerRegistry.remove(id);
			}
		}

		@Override
		public boolean online(UUID player) {
			return Bukkit.getPlayer(player) != null;
		}

		@Override
		public boolean restrained(UUID player) {
			Player online = Bukkit.getPlayer(player);
			return online != null && detainment.isRestrained(online);
		}
	}

	// ---------------------------------------------------------------------------------------------------------------
	// Core seam installation
	// ---------------------------------------------------------------------------------------------------------------

	@PostConstruct
	public void installCoreSeams() {
		// Runs inside BeanFactory.instantiate(), before GanglandContext's listener and command scans, so every
		// consumer (listeners, commands, the placeholder bean's lazy reads) sees the delegate.
		container.getInstance(GanglandMoneyDropClassifier.class)
		       .install(new CopsMoneyDropSource(container.getInstance(CopManager.class),
		                                        container.getInstance(CivilianNpcRegistry.class)));

		// Seam 2, BankTiers, moved to NpcShopsModuleConfig#installBankTiers() (T-J3, group J) — this module no
		// longer owns banker/trader NPCs or the bank tier catalogue.

		TurfManager         turfs     = container.getInstance(TurfManager.class);
		GangMembership      gangs     = container.getInstance(GangMembership.class);
		CivilianNpcRegistry civilians = container.getInstance(CivilianNpcRegistry.class);

		container.getInstance(WantedKillTrackers.class)
		       .install(new HeatWantedTracker(container.getInstance(ChaseConfigLoader.class),
		                                      container.getInstance(HeatLedger.class),
		                                      container.getInstance(CrimeService.class),
		                                      container.getInstance(KillCombo.class),
			                                      container.getInstance(NpcMarkManager.class), new DefendingOwnTurf(turfs, gangs),
			                                      victim -> civilians.getNpc(victim.getUniqueId()) != null,
			                                      container.getInstance(CopManager.class)::isManagedCop));
	}
}

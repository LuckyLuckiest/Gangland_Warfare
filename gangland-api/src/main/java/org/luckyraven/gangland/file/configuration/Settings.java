package org.luckyraven.gangland.file.configuration;

import lombok.CustomLog;
import lombok.Getter;
import org.luckyraven.keystone.util.NumberUtil;
import org.luckyraven.keystone.economy.Currency;
import org.luckyraven.keystone.exception.PluginException;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileInitializer;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.FileHandlerReader;
import org.luckyraven.keystone.persistence.config.MappingNode;
import org.luckyraven.keystone.persistence.config.NodeReader;
import org.bukkit.Bukkit;
import org.luckyraven.keystone.npc.NpcSupport;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.util.*;

@CustomLog
public class Settings implements FileInitializer {

	private static final @Getter Map<String, Object> settingsMap         = new LinkedHashMap<>();
	private static final @Getter Map<String, Object> settingsPlaceholder = new LinkedHashMap<>();

	// debug configuration
	private static @Getter boolean      debugEnabled;
	private static @Getter List<String> debugModules;
	// update configuration
	private static @Getter boolean      updaterEnabled, notifyPrivilegedPlayers, updaterAutoUpdate;
	// runtime module repository
	private static @Getter String  modulesRepository;
	// language picked
	private static @Getter String  languagePicked;
	// resource pack
	private static @Getter boolean resourcePackEnabled;
	private static @Getter String  resourcePackUrl;
	private static @Getter boolean resourcePackKick;
	// database configuration
	private static @Getter String  databaseType;
	private static @Getter String  mysqlHost, mysqlUsername, mysqlPassword;
	private static @Getter int     mysqlPort;
	private static @Getter boolean sqliteBackup, sqliteFailedMysql, autoSave, autoSaveDebug;
	private static @Getter int    autoSaveTime, offlineCacheMinutes;
	private static @Getter double cleanUpTime;
	// inventory configuration
	private static @Getter String inventoryFillItem, inventoryFillName, inventoryLineItem, inventoryLineName, nextPage,
			previousPage, homePage;
	// text prompt
	private static @Getter String textPromptMode;
	// economy
	private static @Getter String moneySymbol, balanceFormat;
	private static @Getter boolean    balanceFormatEnabled;
	// user configuration
	private static @Getter BigDecimal userInitialBalance;
	private static @Getter BigDecimal userMaxBalance;
	private static @Getter BigDecimal bankInitialBalance;
	private static @Getter BigDecimal bankCreateFee;
	/** Moved to banker_settings.yml in 0.15.1: this field reads settings.yml only; the gangland-npc-shops module reads its own file. */
	@Deprecated
	private static @Getter BigDecimal bankRenameFee;
	private static @Getter long       bankResetPeriodSeconds;
	// user levels
	private static @Getter int        userMaxLevel, userLevelBaseAmount;
	private static @Getter String  userLevelFormula;
	private static @Getter int     userSkillUpgrade;
	private static @Getter double  userSkillCost;
	private static @Getter String  userSkillFormula;
	// user death
	private static @Getter boolean deathEnabled, deathMoneyCommandEnabled, deathLoseMoney;
	private static @Getter boolean hospitalEnabled;
	private static @Getter int     hospitalShieldSeconds;
	private static @Getter List<String> deathMoneyCommandExecutables;
	private static @Getter String       deathLoseMoneyFormula;
	private static @Getter double       deathThreshold;
	// respawn
	private static @Getter boolean      respawnEnabled;
	private static @Getter int          respawnDelay;
	private static @Getter boolean      respawnScreenEnabled;
	private static @Getter String       respawnScreenTitle, respawnScreenSubtitle;
	private static @Getter boolean    respawnGameModeAllowFly;
	private static @Getter String     respawnGameMode;
	private static @Getter double     respawnHealthAmount;
	private static @Getter int        respawnHungerAmount;
	private static @Getter boolean    respawnTeleportEnabled;
	private static @Getter String     respawnTeleportWaypoint;
	// bounty configuration
	private static @Getter BigDecimal bountyMinimum, bountyTakedownMinimum;
	private static BigDecimal bountyPosterMinimum;
	private static @Getter BigDecimal bountyEachKillValue;
	private static @Getter BigDecimal bountyMaxKill;
	private static @Getter boolean    bountyTimerEnabled;
	private static @Getter double     bountyTimerMultiple, bountyTimerMax;
	private static @Getter int        bountyTimeInterval;
	// wanted configuration
	private static @Getter boolean    selfDefenceEnabled, contactsEnabled;
	private static @Getter int        selfDefenceWindowSeconds, selfDefencePairCooldownSeconds, contactsCooldownSeconds,
			contactsMaxStars;
	private static @Getter double     selfDefenceMinDamage;
	private static @Getter BigDecimal contactsPricePerStar;
	private static @Getter BigDecimal wantedTakeMoneyAmount;
	private static @Getter boolean    wantedTakeMoneyEnabled, bountyPayNotoriety;
	private static @Getter String     wantedTakeMoneyFormula;
	private static @Getter double     wantedTakeMoneyMultiplier, wantedTimerMultiplierAmount;
	private static @Getter boolean wantedEnabled, wantedTimerEnabled, wantedTimerMultiplierEnabled;
	private static @Getter int     wantedTimerTime, wantedLevelIncrement, wantedMaximumLevel;
	/** Moved to copsncrooks/wanted.yml in 0.15.1: this field reads settings.yml only; the cops-n-crooks module reads its own file. */
	@Deprecated
	private static @Getter boolean wantedKillComboEnabled;
	@Deprecated
	private static @Getter int     wantedKillComboResetAfter;
	/** Moved to copsncrooks/wanted.yml in 0.15.1: this field reads settings.yml only; the cops-n-crooks module reads its own file. */
	@Deprecated
	private static @Getter List<Integer> wantedKillCounter;
	// gang configuration
	private static @Getter boolean       gangEnabled;
	/** Moved to gang/gang_settings.yml in 0.15.1: this field reads settings.yml only; the gangland-gang module reads its own file. */
	@Deprecated
	private static @Getter boolean       gangNameDuplicates;
	/** Moved to gang/gang_settings.yml in 0.15.1: this field reads settings.yml only; the gangland-gang module reads its own file. */
	@Deprecated
	private static @Getter String gangRankHead, gangRankTail, gangDisplayNameChar;
	@Deprecated
	private static @Getter BigDecimal gangInitialBalance;
	@Deprecated
	private static @Getter BigDecimal gangCreateFee;
	@Deprecated
	private static @Getter BigDecimal gangMaxBalance;
	@Deprecated
	private static @Getter double     gangContributionRate;
	// civilian AI configuration
	/** Moved to npc/civilians.yml in 0.15.1: this field reads settings.yml only; the gangland-civilians module reads its own file. */
	@Deprecated
	private static @Getter boolean    civilianAiEnabled;
	@Deprecated
	private static @Getter int        civilianAiTickRate;
	// civilian spawner proximity configuration
	@Deprecated
	private static @Getter double     civilianSpawnerActivationRadius;
	@Deprecated
	private static @Getter double     civilianSpawnerDespawnRadius;
	@Deprecated
	private static @Getter int        civilianSpawnerMaxNpcs;
	@Deprecated
	private static @Getter double     civilianSpawnerSoftLeashRadius;
	@Deprecated
	private static @Getter double     civilianSpawnerHardLeashRadius;
	@Deprecated
	private static @Getter int        civilianSpawnerCheckInterval;
	@Deprecated
	private static @Getter String     civilianSpawnerDefaultTypeId;
	// civilian spawn configuration
	@Deprecated
	private static @Getter double     civilianSpawnMinDistance, civilianSpawnMaxDistance,
			civilianSpawnPhase1MinDistance;
	@Deprecated
	private static @Getter double civilianSpawnRadiusShrinkStep, civilianSpawnSpawnerPreferenceRadius,
			civilianSpawnVisibilityCheckDistance;
	@Deprecated
	private static @Getter int civilianSpawnVerticalSearchRange, civilianSpawnYOffset,
			civilianSpawnMinOpenHorizontalSides;
	@Deprecated
	private static @Getter int civilianSpawnPhase1Attempts, civilianSpawnPhase2Attempts;
	@Deprecated
	private static @Getter double civilianSpawnMaxYDiff, civilianSpawnSpawnerMaxYDiff;
	// shared NPC navigation configuration
	@Deprecated
	private static @Getter int npcNavRecalculationTicks, npcNavStuckCheckInterval, npcNavMaxStuckChecks,
			npcNavMaxHopelessStuckChecks, npcNavMinRepathAfterLossTicks;
	@Deprecated
	private static @Getter double npcNavHopelessCloseThreshold, npcNavMinProgressDistance, npcNavRangedMinDistance,
			npcNavRangedMaxDistance;
	// cop core configuration
	/** Moved to copsncrooks/cops.yml and copsncrooks/detainment.yml in 0.15.1: this field reads settings.yml only; the cops-n-crooks module reads its own file. */
	@Deprecated
	private static @Getter int copMaxPerPlayer, copAiTickRate, copSpawnCheckRate, copMaxCuffAttempts,
			copCuffCooldownTicks, copAttackCooldownTicks;
	@Deprecated
	private static @Getter double copCuffRadius, copAlertRange, copCombatRange;
	// cop count configuration
	@Deprecated
	private static @Getter boolean copCountFormulaEnabled;
	@Deprecated
	private static @Getter String  copCountFormula;
	@Deprecated
	private static @Getter int     copCountBase, copCountPerLevel, copCountMax;
	// cop spawn configuration
	@Deprecated
	private static @Getter double copSpawnMinDistance, copSpawnMaxDistance, copSpawnPhase1MinDistance;
	@Deprecated
	private static @Getter double copSpawnRadiusShrinkStep, copSpawnSpawnerPreferenceRadius,
			copSpawnVisibilityCheckDistance;
	@Deprecated
	private static @Getter int copSpawnVerticalSearchRange, copSpawnYOffset, copSpawnMinOpenHorizontalSides;
	@Deprecated
	private static @Getter int copSpawnPhase1Attempts, copSpawnPhase2Attempts;
	@Deprecated
	private static @Getter double copSpawnMaxYDiff, copSpawnSpawnerMaxYDiff;
	// cop pursuit leash configuration
	@Deprecated
	private static @Getter double     copPursuitMaxDistance;
	@Deprecated
	private static @Getter int        copPursuitMaxTicks;
	// cop return / despawn configuration
	@Deprecated
	private static @Getter int        copReturnMaxTicks;
	@Deprecated
	private static @Getter double     copReturnStationArrivalDistance;
	// cop misc configuration
	@Deprecated
	private static @Getter int        jailMaxCapacity;
	// detainment transit / guard
	@Deprecated
	private static @Getter int        detainmentTransitDelayTicks;
	@Deprecated
	private static @Getter double     detainmentGuardRadius;
	// detainment break-free minigame
	@Deprecated
	private static @Getter int        detainmentBreakFreeTapsRequired;
	@Deprecated
	private static @Getter int        detainmentBreakFreeResetWindowTicks;
	// detainment handcuff bribe
	@Deprecated
	private static @Getter double     detainmentHandcuffBribeBaseCost;
	@Deprecated
	private static @Getter double     detainmentHandcuffBribePerLevel;
	// detainment bail
	@Deprecated
	private static @Getter double     detainmentBailBaseCost;
	@Deprecated
	private static @Getter double     detainmentBailPerLevel;
	// detainment jail bribe
	@Deprecated
	private static @Getter double     detainmentJailBribeBaseCost;
	@Deprecated
	private static @Getter double     detainmentJailBribePerLevel;
	@Deprecated
	private static @Getter double     detainmentJailBribeSuccessChance;
	@Deprecated
	private static @Getter int        detainmentJailBribeFailPenaltySeconds;
	// detainment sentence
	@Deprecated
	private static @Getter int        detainmentSentenceBaseSeconds;
	@Deprecated
	private static @Getter int        detainmentSentencePerWantedLevelSeconds;
	// detainment fallback exit waypoint
	@Deprecated
	private static @Getter String     detainmentFallbackExitWaypoint;
	// detainment sounds (XSound names; built into SoundEffect at playback)
	@Deprecated
	private static @Getter String     detainmentBailSuccessSound;
	@Deprecated
	private static @Getter String     detainmentBribeSuccessSound;
	@Deprecated
	private static @Getter String     detainmentBribeFailSound;
	@Deprecated
	private static @Getter String     detainmentTransitCommitSound;
	@Deprecated
	private static @Getter String     detainmentSentenceCompleteSound;
	// gadget - jetpack
	/** Moved to gadget/gadget_settings.yml in 0.15.1: this field reads settings.yml only; the gangland-gadget module reads its own file. */
	@Deprecated
	private static @Getter int        gadgetJetpackThrustRampTicks;
	@Deprecated
	private static @Getter double     gadgetJetpackDescentAccel;
	@Deprecated
	private static @Getter double     gadgetJetpackMaxDescentSpeed;
	@Deprecated
	private static @Getter double     gadgetJetpackHorizInfluence;
	@Deprecated
	private static @Getter double     gadgetJetpackMaxHorizSpeed;
	// gadget - car
	@Deprecated
	private static @Getter double     gadgetCarReverseSpeedRatio;
	@Deprecated
	private static @Getter double     gadgetCarHardBrakeMultiplier;
	@Deprecated
	private static @Getter int        gadgetCarFuelConsumePerTick;
	// shop configuration (WS4 G1a: Trader/Banker NPC-specific knobs moved to module-owned
	// npc/trader_settings.yml and npc/banker_settings.yml — Max_Mode_Multiplier is the one survivor,
	// shared by the admin editor and the trader browser, so it stays core under its own Shop: block)
	private static @Getter int        shopMaxModeMultiplier;
	// money drop (cash items dropped by mobs / cops / civilians / players on death)
	private static @Getter boolean       moneyDropEnabled;
	// turf configuration
	/** Moved to turf/turf_settings.yml in 0.15.1: this field reads settings.yml only; the gangland-turf module reads its own file. */
	@Deprecated
	private static @Getter int           turfIncomeIntervalMinutes;
	@Deprecated
	private static @Getter BigDecimal    turfDefaultIncomeAmount;
	@Deprecated
	private static @Getter String        turfWandItemType;
	@Deprecated
	private static @Getter int           turfVisualizationDurationSeconds;
	@Deprecated
	private static @Getter String        turfVisualizationParticle;
	@Deprecated
	private static @Getter boolean       turfShowEnterTitle;
	// turf - capture
	@Deprecated
	private static @Getter int           turfCaptureDurationSeconds;
	@Deprecated
	private static @Getter int           turfCaptureUnclaimedPhase1Seconds;
	@Deprecated
	private static @Getter int           turfCaptureUnclaimedPhase2Seconds;
	@Deprecated
	private static @Getter int           turfCaptureCooldownMinutes;
	@Deprecated
	private static @Getter int           turfCaptureAbandonGraceSeconds;
	@Deprecated
	private static @Getter int           turfCapturePostLogoffProtectionMinutes;
	@Deprecated
	private static @Getter int           turfCaptureInactivityAutoReleaseDays;
	@Deprecated
	private static @Getter boolean       turfCaptureSoundEnabled;
	@Deprecated
	private static @Getter boolean       turfCaptureBroadcastGlobally;
	@Deprecated
	private static @Getter List<Integer> turfCaptureProgressMilestones;
	// turf - sounds
	@Deprecated
	private static @Getter String        turfCaptureSoundStartName, turfCaptureSoundCompleteName,
			turfCaptureSoundFailedName, turfCaptureSoundTickName, turfCaptureSoundUnclaimedName;
	@Deprecated
	private static @Getter double turfCaptureSoundStartVolume, turfCaptureSoundCompleteVolume,
			turfCaptureSoundFailedVolume, turfCaptureSoundTickVolume, turfCaptureSoundUnclaimedVolume;
	@Deprecated
	private static @Getter double turfCaptureSoundStartPitch, turfCaptureSoundCompletePitch,
			turfCaptureSoundFailedPitch, turfCaptureSoundTickPitch, turfCaptureSoundUnclaimedPitch;
	// turf - contribution
	@Deprecated
	private static @Getter double      turfContributionDefenderPresenceTick;
	@Deprecated
	private static @Getter double      turfContributionAttackerPresenceTick;
	@Deprecated
	private static @Getter double      turfContributionCaptureCompleteBonus;
	@Deprecated
	private static @Getter double      turfContributionDefenseSuccessBonus;
	// signs - legacy header aliases (rewritten onto the generic item-buy/item-sell pair)
	private static @Getter String      signsLegacyWeaponBuy;
	private static @Getter String      signsLegacyWeaponSell;
	private static @Getter String      signsLegacyAmmoBuy;
	private static @Getter String      signsLegacyAmmoSell;
	private static @Getter String      signsLegacyWearableBuy;
	private static @Getter String      signsLegacyWearableSell;
	private final          FileHandler fileHandler;

	public Settings(FileManager fileManager) {
		try {
			String fileName = "settings";

			fileManager.checkFileLoaded(fileName);

			this.fileHandler = Objects.requireNonNull(fileManager.getFile(fileName));
		} catch (IOException exception) {
			throw new PluginException(exception);
		}
	}

	public static String formatDouble(double value) {
		return NumberUtil.formatDouble(format(value), value);
	}

	/** Bounty heat at which a face goes up on a [glw-bounty] poster sign (api 3.0 addition). */
	public static BigDecimal getBountyPosterMinimum() {
		return bountyPosterMinimum;
	}

	/**
	 * BigDecimal-aware currency formatter. When {@code Balance_Format.Enable} is on, delegates to
	 * {@link #formatDouble(double)} via {@code doubleValue()} so the configured {@code Format} pattern applies
	 * (exact amount, no K/M/B suffix); values beyond {@code 2^53} lose precision in the rendered string but still
	 * round-trip through the DB via {@link Currency#plainString(BigDecimal)}. When disabled, falls back to the
	 * compact K/M/B notation.
	 */
	public static String formatAmount(BigDecimal value) {
		if (!balanceFormatEnabled) return NumberUtil.valueFormat(value);
		return formatDouble(value == null ? 0D : value.doubleValue());
	}

	/**
	 * Whether Citizens is installed and enabled right now. Not a YAML-backed setting — a plain computed check —
	 * but {@code @ListenerHandler}'s {@code condition} attribute only resolves against methods declared on this
	 * class (see {@link #getSetting}), so a listener whose {@code @EventHandler} parameter type is a Citizens
	 * event (e.g. {@code NPCRightClickEvent}) gates its own registration with
	 * {@code @ListenerHandler(condition = "isCitizensAvailable")}: Bukkit's reflective scan resolves every
	 * {@code @EventHandler} method's parameter type eagerly, and on a Citizens-less server that throws
	 * {@code NoClassDefFoundError} uncaught out of {@code ListenerService.registerEvents()} (Keystone's own guard
	 * catches the first attempt and falls back to Bukkit's un-guarded registration, which throws the same way) —
	 * skipping construction/registration entirely is the only fix that does not touch Keystone
	 * (REVIEW-gangland-RI.md finding I-2).
	 */
	public static boolean isCitizensAvailable() {
		return NpcSupport.available();
	}

	/**
	 * Whether Bartizan is installed and enabled right now. Same shape and same reason as
	 * {@link #isCitizensAvailable()}: a class whose method signature names a Bartizan type must gate its own
	 * construction/registration with {@code condition = "isBartizanAvailable"} rather than rely on a null-check
	 * inside the body, since Bukkit's reflective scan resolves every signature's parameter/return types eagerly
	 * (WS7 — gadget's `module.yml` drops `Plugins: [Bartizan]`, so Bartizan is no longer fail-fast guaranteed).
	 */
	public static boolean isBartizanAvailable() {
		return Bukkit.getPluginManager().isPluginEnabled("Bartizan");
	}

	public static Method getSetting(String methodName) {
		Method[] methods = Settings.class.getDeclaredMethods();

		for (Method method : methods) {
			if (!method.getName().endsWith(methodName)) continue;

			return method;
		}

		return null;
	}

	private static String format(double value) {
		if (balanceFormatEnabled) return String.format(balanceFormat, value);
		return String.valueOf(value);
	}

	/**
	 * Descend into {@code key} if it exists as a mapping. Returns {@code null} when absent — the scalar helpers below
	 * handle null readers by returning the default.
	 */
	private static NodeReader section(NodeReader parent, String key, ConfigReport report) {
		if (parent == null) return null;
		MappingNode child = parent.get(key).asMapping().orNull();
		if (child == null) return null;
		return NodeReader.of(child, report);
	}

	private static String str(NodeReader parent, String key, String def) {
		if (parent == null) return def;
		return parent.get(key).asString().orDefault(def);
	}

	private static int intVal(NodeReader parent, String key, int def) {
		if (parent == null) return def;
		return parent.get(key).asInt().orDefault(def);
	}

	private static double dbl(NodeReader parent, String key, double def) {
		if (parent == null) return def;
		return parent.get(key).asDouble().orDefault(def);
	}

	/**
	 * Currency-typed parser. Reads the YAML value as a string so literals bigger than {@code 2^53} round-trip without
	 * {@code double} precision loss. Falls back to {@code def} (parsed as a plain-decimal string) if the key is missing
	 * or malformed.
	 */
	private static BigDecimal money(NodeReader parent, String key, String def) {
		if (parent == null) return Currency.parse(def);
		String raw = parent.get(key).asString().orDefault(def);
		try {
			return Currency.parse(raw);
		} catch (NumberFormatException e) {
			return Currency.parse(def);
		}
	}

	private static boolean bool(NodeReader parent, String key, boolean def) {
		if (parent == null) return def;
		return parent.get(key).asBool().orDefault(def);
	}

	// ── Section / scalar helpers ───────────────────────────────────────────────
	// Settings uses Bukkit's dotted-path convention heavily, but NodeReader only does literal key lookups.
	// These helpers walk a single step into a sub-mapping and return a reader pinned to it, producing a
	// wrapper that is safe to invoke with default fallbacks even when the section is absent.

	private static List<String> strList(NodeReader parent, String key) {
		if (parent == null) return Collections.emptyList();
		return parent.get(key).asList().ofStrings().orEmpty();
	}

	private static List<Integer> intList(NodeReader parent, String key) {
		if (parent == null) return Collections.emptyList();
		return parent.get(key).asList().ofInts().orEmpty();
	}

	/**
	 * WS4 G1a fix round 1 (F2): fires a distinct, actionable warning when a legacy block is still present in a
	 * core-owned file after those keys moved to a module-owned YAML. Runs once per {@link #init()} call (settings
	 * call sites) — once at boot, once per {@code /glw reload} — naming the file the keys moved to, the module
	 * that extracted them and the migration doc, since customised values are not auto-migrated and would
	 * otherwise silently do nothing with no clue why. Generalized in WS3 G4 (0.10.0) from the Trader:/Banker:-only
	 * helper WS4 G1a introduced (module became a parameter instead of a hard-coded {@code "npc-shops"}), and
	 * again in WS6 G3 so a legacy <b>message</b> block ({@code message_<lang>.yml}, not just {@code settings.yml})
	 * can reuse it too — {@code sourceFile} is now a parameter instead of a hard-coded {@code "settings.yml"};
	 * package-private (not private) so {@link Messages#init} can call it for the civilians worked example.
	 */
	static void warnIfLegacyShopBlockPresent(boolean present, String legacyKey, String movedTo, String module,
	                                          String sourceFile) {
		if (!present) return;
		log.warn("{} still has a legacy '{}:' block — those keys moved to " +
		         "plugins/Gangland_Warfare/{} (extracted by the {} module); customised values are NOT " +
		         "auto-migrated and must be copied over by hand. See documentation/migration-0.10.0.md.",
		         sourceFile, legacyKey, movedTo, module);
	}

	@Override
	public FileHandler getFileHandler() {
		return fileHandler;
	}

	@Override
	public void initialize() {
		init();
	}

	private void init() {
		ConfigReport report = new ConfigReport();
		NodeReader   root   = FileHandlerReader.read(fileHandler, report);

		// debug configuration
		NodeReader debug = section(root, "Debug", report);
		debugEnabled = bool(debug, "Enabled", false);
		debugModules = strList(debug, "Modules");

		// update configuration
		NodeReader updateChecker = section(root, "Update_Checker", report);
		updaterEnabled          = bool(updateChecker, "Enable", true);
		notifyPrivilegedPlayers = bool(updateChecker, "Notify_Privileged_Players", false);
		updaterAutoUpdate       = bool(updateChecker, "Auto_Download", true);

		// runtime modules
		NodeReader modules = section(root, "Modules", report);
		modulesRepository = str(modules, "Repository", "https://repo1.maven.org/maven2/");

		// language picked
		languagePicked = str(root, "Language", "en");

		// resource pack
		NodeReader resourcePack = section(root, "Resource_Pack", report);
		resourcePackEnabled = bool(resourcePack, "Enable", true);
		resourcePackUrl     = str(resourcePack, "URL", "");
		resourcePackKick    = bool(resourcePack, "Kick", false);

		// database
		NodeReader database        = section(root, "Database", report);
		NodeReader mysql           = section(database, "MySQL", report);
		NodeReader sqlite          = section(database, "SQLite", report);
		NodeReader autoSaveSection = section(database, "Auto_Save", report);
		NodeReader cleanUp         = section(database, "Clean_Up", report);

		databaseType      = str(database, "Type", "sqlite");
		mysqlHost         = str(mysql, "Host", "localhost");
		mysqlUsername     = str(mysql, "Username", "root");
		mysqlPassword     = str(mysql, "Password", "");
		mysqlPort         = intVal(mysql, "Port", 3306);
		sqliteBackup      = bool(sqlite, "Backup", false);
		sqliteFailedMysql = bool(sqlite, "Failed_MySQL", true);
		autoSave          = bool(autoSaveSection, "Enable", true);
		autoSaveDebug     = bool(autoSaveSection, "Debug", true);
		autoSaveTime      = intVal(autoSaveSection, "Time", 10);
		offlineCacheMinutes = Math.max(1, intVal(autoSaveSection, "Offline_Cache_Minutes", 30));
		cleanUpTime       = dbl(cleanUp, "Time", 30);

		// inventory
		NodeReader inventory      = section(root, "Inventory", report);
		NodeReader inventoryFill  = section(inventory, "Fill", report);
		NodeReader inventoryLine  = section(inventory, "Line", report);
		NodeReader multiInventory = section(inventory, "Multi_Inventory", report);

		inventoryFillItem = str(inventoryFill, "Item", "BLACK_STAINED_GLASS_PANE");
		inventoryFillName = str(inventoryFill, "Name", " ");
		inventoryLineItem = str(inventoryLine, "Item", "WHITE_STAINED_GLASS_PANE");
		inventoryLineName = str(inventoryLine, "Name", " ");

		nextPage     = str(multiInventory, "Next_Page",
		                   "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvOTYzMzlmZjJlNTM0MmJhMThiZGM0OGE5OWNjYTY1ZDEyM2NlNzgxZDg3ODI3MmY5ZDk2NGVhZDNiOGFkMzcwIn19fQ==");
		previousPage = str(multiInventory, "Previous_Page",
		                   "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZjg0ZjU5NzEzMWJiZTI1ZGMwNThhZjg4OGNiMjk4MzFmNzk1OTliYzY3Yzk1YzgwMjkyNWNlNGFmYmEzMzJmYyJ9fX0=");
		homePage     = str(multiInventory, "Home_Page",
		                   "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZjg0ZjU5NzEzMWJiZTI1ZGMwNThhZjg4OGNiMjk4MzFmNzk1OTliYzY3Yzk1YzgwMjkyNWNlNGFmYmEzMzJmYyJ9fX0=");

		// text prompt
		textPromptMode = str(section(root, "Text_Prompt", report), "Mode", "auto");

		// economy
		moneySymbol = str(root, "Money_Symbol", "$").substring(0, 1);
		NodeReader balanceFormatSection = section(root, "Balance_Format", report);
		balanceFormatEnabled = bool(balanceFormatSection, "Enable", true);
		balanceFormat        = str(balanceFormatSection, "Format", "%,.2f");

		// user
		NodeReader user    = section(root, "User", report);
		NodeReader account = section(user, "Account", report);
		NodeReader bank    = section(user, "Bank", report);
		NodeReader level   = section(user, "Level", report);
		NodeReader skill   = section(level, "Skill", report);

		userInitialBalance     = money(account, "Initial_Balance", "0");
		userMaxBalance         = money(account, "Maximum_Balance", "10000000");
		bankInitialBalance     = money(bank, "Initial_Balance", "0");
		bankCreateFee          = money(bank, "Create_Cost", "5000");
		bankRenameFee          = money(bank, "Rename_Fee", "1000");
		bankResetPeriodSeconds = intVal(bank, "Reset_Period_Seconds", 86_400);
		userMaxLevel           = intVal(level, "Maximum_Level", 100);
		userLevelBaseAmount    = intVal(level, "Base_Amount", 1_000);
		userLevelFormula       = str(level, "Formula", "base * level ^ 1.5");
		userSkillUpgrade       = intVal(skill, "Upgrade", 1);
		userSkillCost          = dbl(skill, "Cost", 500);
		userSkillFormula       = str(skill, "Formula", "base * level ^ 1.8");

		// user death
		NodeReader death      = section(user, "Death", report);
		NodeReader deathMoney = section(death, "Money", report);
		NodeReader deathCmd   = section(deathMoney, "Command", report);

		deathEnabled                 = bool(death, "Enable", true);
		deathMoneyCommandEnabled     = bool(deathCmd, "Enable", false);
		deathMoneyCommandExecutables = strList(deathCmd, "Executable");
		deathLoseMoney               = bool(deathMoney, "Lose_Money", true);
		deathLoseMoneyFormula        = str(deathMoney, "Formula", "balance * 0.15");
		deathThreshold               = dbl(deathMoney, "Threshold", 1_000);

		NodeReader hospital = section(death, "Hospital", report);

		hospitalEnabled       = bool(hospital, "Enable", true);
		hospitalShieldSeconds = intVal(hospital, "Shield_Seconds", 5);

		// respawn
		NodeReader respawn  = section(death, "Respawn", report);
		NodeReader screen   = section(respawn, "Screen", report);
		NodeReader gameMode = section(respawn, "GameMode", report);
		NodeReader teleport = section(respawn, "Teleport", report);

		respawnEnabled          = bool(respawn, "Enable", false);
		respawnDelay            = intVal(respawn, "Delay", 10);
		respawnScreenEnabled    = bool(screen, "Enable", true);
		respawnScreenTitle      = str(screen, "Title", "&cWASTED");
		respawnScreenSubtitle   = str(screen, "Subtitle", "&7Respawning after &a%time% &7seconds");
		respawnGameMode         = str(gameMode, "Change_To", "spectator");
		respawnGameModeAllowFly = bool(gameMode, "Allow_Fly", true);
		respawnHealthAmount     = dbl(respawn, "Health", 20);
		respawnHungerAmount     = intVal(respawn, "Hunger", 20);
		respawnTeleportEnabled  = bool(teleport, "Enable", false);
		respawnTeleportWaypoint = str(teleport, "Waypoint", "spawn");

		// bounty
		NodeReader bounty      = section(root, "Bounty", report);
		NodeReader bountyKill  = section(bounty, "Kill", report);
		NodeReader bountyTimer = section(bounty, "Repeating_Timer", report);

		bountyMinimum       = money(bounty, "Minimum", "0");
		bountyEachKillValue = money(bountyKill, "Each", "5");
		bountyMaxKill       = money(bountyKill, "Maximum", "50000");
		bountyPayNotoriety  = bool(bounty, "Pay_Notoriety", false);
		bountyTakedownMinimum = money(bounty, "Takedown_Minimum", "100");
		NodeReader bountyPoster = section(bounty, "Poster", report);
		bountyPosterMinimum     = money(bountyPoster, "Minimum", "1000");
		bountyTimerEnabled  = bool(bountyTimer, "Enable", true);
		bountyTimerMultiple = dbl(bountyTimer, "Multiple", 2);
		bountyTimeInterval  = intVal(bountyTimer, "Time", 300);
		bountyTimerMax      = dbl(bountyTimer, "Maximum", 20_000);

		// wanted
		NodeReader wanted             = section(root, "Wanted", report);
		NodeReader wantedTakeMoney    = section(wanted, "Take_Money", report);
		NodeReader wantedTimer        = section(wanted, "Repeating_Timer", report);
		NodeReader wantedMultiplier   = section(wantedTimer, "Multiplier", report);
		NodeReader wantedLevel        = section(wanted, "Level", report);
		NodeReader wantedKillComboSec = section(wanted, "Kill_Combo", report);
		NodeReader selfDefence        = section(wanted, "Self_Defence", report);
		NodeReader contacts           = section(wanted, "Contacts", report);

		wantedEnabled                = bool(wanted, "Enable", true);
		wantedTakeMoneyEnabled       = bool(wantedTakeMoney, "Enable", false);
		wantedTakeMoneyFormula       = str(wantedTakeMoney, "Formula", "amount * multiplier ^ wanted");
		wantedTakeMoneyAmount        = money(wantedTakeMoney, "Amount", "50");
		wantedTakeMoneyMultiplier    = dbl(wantedTakeMoney, "Multiplier", 5);
		selfDefenceEnabled             = bool(selfDefence, "Enable", true);
		selfDefenceWindowSeconds       = intVal(selfDefence, "Window_Seconds", 8);
		selfDefenceMinDamage           = dbl(selfDefence, "Min_Damage", 2.0);
		selfDefencePairCooldownSeconds = intVal(selfDefence, "Pair_Cooldown_Seconds", 600);
		contactsEnabled                = bool(contacts, "Enable", true);
		contactsPricePerStar           = money(contacts, "Price_Per_Star", "1000");
		contactsCooldownSeconds        = intVal(contacts, "Cooldown_Seconds", 600);
		contactsMaxStars               = intVal(contacts, "Max_Stars", 2);
		wantedTimerEnabled           = bool(wantedTimer, "Enable", true);
		wantedTimerTime              = intVal(wantedTimer, "Time", 120);
		wantedTimerMultiplierEnabled = bool(wantedMultiplier, "Enable", true);
		wantedTimerMultiplierAmount  = dbl(wantedMultiplier, "Amount", 1.1);
		wantedLevelIncrement         = intVal(wantedLevel, "Increment", 1);
		wantedMaximumLevel           = intVal(wantedLevel, "Maximum", 5);
		wantedKillComboEnabled       = bool(wantedKillComboSec, "Enable", true);
		wantedKillComboResetAfter    = intVal(wantedKillComboSec, "Reset_After", 10);
		wantedKillCounter            = intList(wantedKillComboSec, "Kill_Counter");
		// 0.15.0 shipped settings.yml supplied this list; the fresh file no longer does, so a 2.1-built module
		// reading the deprecated getter must still see the old shipped value
		if (wantedKillCounter.isEmpty()) {
			wantedKillCounter = Arrays.asList(2, 5, 10, 15, 20);
		}

		// gang
		NodeReader gang        = section(root, "Gang", report);
		NodeReader gangRank    = section(gang, "Rank", report);
		NodeReader gangAccount = section(gang, "Account", report);

		gangEnabled          = bool(gang, "Enable", true);
		gangNameDuplicates   = bool(gang, "Name_Duplicates", false);
		gangRankHead         = str(gangRank, "Head", "member");
		gangRankTail         = str(gangRank, "Tail", "owner");
		String displayNameChar = str(gang, "Display_Name_Char", "*");
		gangDisplayNameChar    = displayNameChar.isEmpty() ? "*" : displayNameChar.substring(0, 1);
		gangInitialBalance   = money(gangAccount, "Initial_Balance", "0");
		gangCreateFee        = money(gangAccount, "Create_Cost", "100000");
		gangMaxBalance       = money(gangAccount, "Maximum_Balance", "100000000000");
		gangContributionRate = dbl(gangAccount, "Contribution_Rate", 1_000);

		// civilian
		NodeReader civilian                 = section(root, "Civilians", report);
		NodeReader civilianBehaviour        = section(civilian, "Behaviour", report);
		NodeReader civilianSpawnerProximity = section(civilian, "Spawner_Proximity", report);
		NodeReader civiliansSpawn           = section(civilian, "Spawn", report);

		civilianAiEnabled  = bool(civilianBehaviour, "Enabled", true);
		civilianAiTickRate = intVal(civilianBehaviour, "AI_Tick_Rate", 20);

		civilianSpawnerActivationRadius = dbl(civilianSpawnerProximity, "Activation_Radius", 60.0);
		civilianSpawnerDespawnRadius    = dbl(civilianSpawnerProximity, "Despawn_Radius", 80.0);
		civilianSpawnerMaxNpcs          = intVal(civilianSpawnerProximity, "Max_Npcs_Per_Spawner", 5);
		civilianSpawnerSoftLeashRadius  = dbl(civilianSpawnerProximity, "Npc_Soft_Leash_Radius", 30.0);
		civilianSpawnerHardLeashRadius  = dbl(civilianSpawnerProximity, "Npc_Hard_Leash_Radius", 50.0);
		civilianSpawnerCheckInterval    = intVal(civilianSpawnerProximity, "Check_Interval", 100);
		civilianSpawnerDefaultTypeId    = str(civilianSpawnerProximity, "Default_Type_Id", "");

		civilianSpawnMinDistance             = dbl(civiliansSpawn, "Min_Distance", 10.0);
		civilianSpawnMaxDistance             = dbl(civiliansSpawn, "Max_Distance", 50.0);
		civilianSpawnPhase1MinDistance       = dbl(civiliansSpawn, "Phase1_Min_Distance", 30.0);
		civilianSpawnRadiusShrinkStep        = dbl(civiliansSpawn, "Radius_Shrink_Step", 5.0);
		civilianSpawnVerticalSearchRange     = intVal(civiliansSpawn, "Vertical_Search_Range", 10);
		civilianSpawnYOffset                 = intVal(civiliansSpawn, "Y_Offset", 0);
		civilianSpawnMinOpenHorizontalSides  = intVal(civiliansSpawn, "Min_Open_Sides", 2);
		civilianSpawnSpawnerPreferenceRadius = dbl(civiliansSpawn, "Spawner_Preference_Radius", 80.0);
		civilianSpawnVisibilityCheckDistance = dbl(civiliansSpawn, "Visibility_Check_Distance", 48.0);
		civilianSpawnPhase1Attempts          = intVal(civiliansSpawn, "Phase1_Attempts", 20);
		civilianSpawnPhase2Attempts          = intVal(civiliansSpawn, "Phase2_Attempts", 15);
		civilianSpawnMaxYDiff                = dbl(civiliansSpawn, "Max_Y_Diff", 4.0);
		civilianSpawnSpawnerMaxYDiff         = dbl(civiliansSpawn, "Spawner_Max_Y_Diff", 16.0);

		// shared NPC navigation
		NodeReader npcNav = section(root, "NPC_Navigation", report);
		npcNavRecalculationTicks      = intVal(npcNav, "Recalculation_Ticks", 10);
		npcNavStuckCheckInterval      = intVal(npcNav, "Stuck_Check_Interval", 5);
		npcNavMaxStuckChecks          = intVal(npcNav, "Max_Stuck_Checks", 3);
		npcNavMaxHopelessStuckChecks  = intVal(npcNav, "Max_Hopeless_Stuck_Checks", 6);
		npcNavMinRepathAfterLossTicks = intVal(npcNav, "Min_Repath_After_Loss_Ticks", 2);
		npcNavHopelessCloseThreshold  = dbl(npcNav, "Hopeless_Close_Threshold", 8.0);
		npcNavMinProgressDistance     = dbl(npcNav, "Min_Progress_Distance", 0.75);
		npcNavRangedMinDistance       = dbl(npcNav, "Ranged_Min_Distance", 7.0);
		npcNavRangedMaxDistance       = dbl(npcNav, "Ranged_Max_Distance", 12.0);

		// cop core
		NodeReader cop         = section(root, "Cops", report);
		NodeReader copBehavior = section(cop, "Behaviour", report);
		NodeReader copsCount   = section(cop, "Count", report);
		NodeReader copsSpawn   = section(cop, "Spawn", report);
		NodeReader copsPursuit = section(cop, "Pursuit", report);
		NodeReader copsReturn  = section(cop, "Return", report);

		copMaxPerPlayer        = intVal(copBehavior, "Max_Per_Player", 8);
		copAiTickRate          = intVal(copBehavior, "AI_Tick_Rate", 10);
		copSpawnCheckRate      = intVal(copBehavior, "Spawn_Check_Rate", 40);
		copCuffRadius          = dbl(copBehavior, "Cuff_Radius", 3.0);
		copMaxCuffAttempts     = intVal(copBehavior, "Max_Cuff_Attempts", 3);
		copCuffCooldownTicks   = intVal(copBehavior, "Cuff_Cooldown_Ticks", 100);
		copAlertRange          = dbl(copBehavior, "Alert_Range", 40.0);
		copCombatRange         = dbl(copBehavior, "Combat_Range", 4.0);
		copAttackCooldownTicks = intVal(copBehavior, "Attack_Cooldown_Ticks", 20);

		copCountFormulaEnabled = bool(copsCount, "Formula_Enabled", false);
		copCountFormula        = str(copsCount, "Formula", "base + (level - 1) * perLevel");
		copCountBase           = intVal(copsCount, "Base", 2);
		copCountPerLevel       = intVal(copsCount, "Per_Level", 1);
		copCountMax            = intVal(copsCount, "Max", 8);

		copSpawnMinDistance             = dbl(copsSpawn, "Min_Distance", 10.0);
		copSpawnMaxDistance             = dbl(copsSpawn, "Max_Distance", 50.0);
		copSpawnPhase1MinDistance       = dbl(copsSpawn, "Phase1_Min_Distance", 30.0);
		copSpawnRadiusShrinkStep        = dbl(copsSpawn, "Radius_Shrink_Step", 5.0);
		copSpawnVerticalSearchRange     = intVal(copsSpawn, "Vertical_Search_Range", 10);
		copSpawnYOffset                 = intVal(copsSpawn, "Y_Offset", 0);
		copSpawnMinOpenHorizontalSides  = intVal(copsSpawn, "Min_Open_Sides", 2);
		copSpawnSpawnerPreferenceRadius = dbl(copsSpawn, "Spawner_Preference_Radius", 80.0);
		copSpawnVisibilityCheckDistance = dbl(copsSpawn, "Visibility_Check_Distance", 48.0);
		copSpawnPhase1Attempts          = intVal(copsSpawn, "Phase1_Attempts", 20);
		copSpawnPhase2Attempts          = intVal(copsSpawn, "Phase2_Attempts", 15);
		copSpawnMaxYDiff                = dbl(copsSpawn, "Max_Y_Diff", 4.0);
		copSpawnSpawnerMaxYDiff         = dbl(copsSpawn, "Spawner_Max_Y_Diff", 16.0);

		copPursuitMaxDistance = dbl(copsPursuit, "Max_Distance", 80.0);
		copPursuitMaxTicks    = intVal(copsPursuit, "Max_Ticks", 120);

		copReturnMaxTicks               = intVal(copsReturn, "Max_Ticks", 600);
		copReturnStationArrivalDistance = dbl(copsReturn, "Station_Arrival_Distance", 3.0);

		// detainment
		NodeReader detainment    = section(root, "Detainment", report);
		NodeReader jail          = section(detainment, "Jail", report);
		NodeReader transit       = section(detainment, "Transit", report);
		NodeReader breakFree     = section(detainment, "Break_Free", report);
		NodeReader handcuffBribe = section(detainment, "Handcuff_Bribe", report);
		NodeReader detainBail    = section(detainment, "Bail", report);
		NodeReader jailBribe     = section(detainment, "Jail_Bribe", report);
		NodeReader sentence      = section(detainment, "Sentence", report);
		NodeReader detainSounds  = section(detainment, "Sounds", report);

		jailMaxCapacity = intVal(jail, "Max_Capacity", 10);

		detainmentTransitDelayTicks = intVal(transit, "Delay_Ticks", 400);
		detainmentGuardRadius       = dbl(transit, "Guard_Radius", 5.0);

		detainmentBreakFreeTapsRequired     = intVal(breakFree, "Taps_Required", 25);
		detainmentBreakFreeResetWindowTicks = intVal(breakFree, "Reset_Window_Ticks", 40);

		detainmentHandcuffBribeBaseCost = dbl(handcuffBribe, "Base_Cost", 500.0);
		detainmentHandcuffBribePerLevel = dbl(handcuffBribe, "Per_Wanted_Level", 250.0);

		detainmentBailBaseCost = dbl(detainBail, "Base_Cost", 2_500.0);
		detainmentBailPerLevel = dbl(detainBail, "Per_Wanted_Level", 1_000.0);

		detainmentJailBribeBaseCost           = dbl(jailBribe, "Base_Cost", 1_000.0);
		detainmentJailBribePerLevel           = dbl(jailBribe, "Per_Wanted_Level", 500.0);
		detainmentJailBribeSuccessChance      = dbl(jailBribe, "Success_Chance", 0.35);
		detainmentJailBribeFailPenaltySeconds = intVal(jailBribe, "Fail_Penalty_Seconds", 60);

		detainmentSentenceBaseSeconds           = intVal(sentence, "Base_Seconds", 180);
		detainmentSentencePerWantedLevelSeconds = intVal(sentence, "Per_Wanted_Level_Seconds", 60);

		detainmentFallbackExitWaypoint = str(detainment, "Fallback_Exit_Waypoint", "spawn");

		detainmentBailSuccessSound      = str(detainSounds, "Bail_Success", "BLOCK_NOTE_BLOCK_PLING");
		detainmentBribeSuccessSound     = str(detainSounds, "Bribe_Success", "ENTITY_VILLAGER_YES");
		detainmentBribeFailSound        = str(detainSounds, "Bribe_Fail", "ENTITY_VILLAGER_NO");
		detainmentTransitCommitSound    = str(detainSounds, "Transit_Commit", "BLOCK_IRON_DOOR_CLOSE");
		detainmentSentenceCompleteSound = str(detainSounds, "Sentence_Complete", "BLOCK_BELL_USE");

		// loot chest — Countdown_Timer/Sound/Allowed_Blocks/Rewards all moved to the gangland-lootchest module's
		// own lootchests/loot_chest_settings.yml (WS3 G4); a leftover legacy block gets the same targeted warning
		// WS4 G1a introduced for Trader:/Banker:, not silent dead weight — see the warnIfLegacyShopBlockPresent
		// call below.

		// money drop — optional section; defaults true when missing
		MappingNode moneyDropNode = root.get("Money_Drop").asMapping().orNull();
		moneyDropEnabled = moneyDropNode == null ||
		                   NodeReader.of(moneyDropNode, report).get("Enabled").asBool().orDefault(true);

		// gadgets
		NodeReader gadgets       = section(root, "Gadgets", report);
		NodeReader gadgetJetpack = section(gadgets, "Jetpack", report);
		NodeReader gadgetCar     = section(gadgets, "Car", report);

		gadgetJetpackThrustRampTicks = intVal(gadgetJetpack, "Thrust_Ramp_Ticks", 20);
		gadgetJetpackDescentAccel    = dbl(gadgetJetpack, "Descent_Accel", 0.022);
		gadgetJetpackMaxDescentSpeed = dbl(gadgetJetpack, "Max_Descent_Speed", -0.5);
		gadgetJetpackHorizInfluence  = dbl(gadgetJetpack, "Horiz_Influence", 0.03);
		gadgetJetpackMaxHorizSpeed   = dbl(gadgetJetpack, "Max_Horiz_Speed", 0.25);

		gadgetCarReverseSpeedRatio   = dbl(gadgetCar, "Reverse_Speed_Ratio", 0.5);
		gadgetCarHardBrakeMultiplier = dbl(gadgetCar, "Hard_Brake_Multiplier", 3.0);
		gadgetCarFuelConsumePerTick  = intVal(gadgetCar, "Fuel_Consume_Per_Tick", 1);

		// shop (Trader:/Banker: NPC-specific knobs moved to module-owned YAML in WS4 G1a; this is the
		// one key both the trader browser and the admin price editor still read from core)
		NodeReader shop = section(root, "Shop", report);
		shopMaxModeMultiplier = intVal(shop, "Max_Mode_Multiplier", 1_000_000);

		// WS4 G1a fix round 1 (F2): a leftover legacy Trader:/Banker: block is not just dead weight (unlike
		// WS1's Scoreboard: block) — those keys had live readers before this move, so an upgrading server's
		// customised values now silently do nothing. section() below touches the block's own root key, so the
		// generic root-level unknown-key line is replaced by this one that actually says where the keys went.
		// It does not silence the leaf keys: section() also registers a reader for the block that nothing reads,
		// so each leaf still gets its own unknown-key line (documented in migration-0.10.0.md section 4).
		warnIfLegacyShopBlockPresent(section(root, "Trader", report) != null, "Trader", "npc/trader_settings.yml",
		                             "npc-shops", "settings.yml");
		warnIfLegacyShopBlockPresent(section(root, "Banker", report) != null, "Banker", "npc/banker_settings.yml",
		                             "npc-shops", "settings.yml");
		warnIfLegacyShopBlockPresent(section(root, "Loot_Chest", report) != null, "Loot_Chest",
		                             "lootchests/loot_chest_settings.yml and lootchests/lootchest_messages.yml",
		                             "gangland-lootchest", "settings.yml");

		// turf
		NodeReader turf          = section(root, "Turf", report);
		NodeReader turfCapture   = section(turf, "Capture", report);
		NodeReader turfSounds    = section(turfCapture, "Sounds", report);
		NodeReader turfStart     = section(turfSounds, "Start", report);
		NodeReader turfDone      = section(turfSounds, "Complete", report);
		NodeReader turfFailed    = section(turfSounds, "Failed", report);
		NodeReader turfTick      = section(turfSounds, "Tick", report);
		NodeReader turfUnclaimed = section(turfSounds, "Unclaimed", report);

		turfIncomeIntervalMinutes        = intVal(turf, "Income_Interval_Minutes", 10);
		turfDefaultIncomeAmount          = money(turf, "Default_Income_Amount", "100");
		turfWandItemType                 = str(turf, "Wand_Item_Type", "CARROT_ON_A_STICK");
		turfVisualizationDurationSeconds = intVal(turf, "Visualization_Duration_Seconds", 30);
		turfVisualizationParticle        = str(turf, "Visualization_Particle", "FLAME");
		turfShowEnterTitle               = bool(turf, "Show_Enter_Title", true);

		turfCaptureDurationSeconds             = intVal(turfCapture, "Duration_Seconds", 180);
		turfCaptureUnclaimedPhase1Seconds      = intVal(turfCapture, "Unclaimed_Phase1_Seconds", 90);
		turfCaptureUnclaimedPhase2Seconds      = intVal(turfCapture, "Unclaimed_Phase2_Seconds", 90);
		turfCaptureCooldownMinutes             = intVal(turfCapture, "Cooldown_Minutes", 15);
		turfCaptureAbandonGraceSeconds         = intVal(turfCapture, "Abandon_Grace_Seconds", 15);
		turfCapturePostLogoffProtectionMinutes = intVal(turfCapture, "Post_Logoff_Protection_Minutes", 10);
		turfCaptureInactivityAutoReleaseDays   = intVal(turfCapture, "Inactivity_Auto_Release_Days", 10);
		turfCaptureSoundEnabled                = bool(turfCapture, "Enable_Sound", true);
		turfCaptureBroadcastGlobally           = bool(turfCapture, "Broadcast_Globally", true);
		turfCaptureProgressMilestones          = intList(turfCapture, "Progress_Milestones");
		if (turfCaptureProgressMilestones.isEmpty()) {
			turfCaptureProgressMilestones = Arrays.asList(25, 50, 75);
		}

		turfCaptureSoundStartName       = str(turfStart, "Name", "BLOCK_NOTE_BLOCK_PLING");
		turfCaptureSoundStartVolume     = dbl(turfStart, "Volume", 1.0);
		turfCaptureSoundStartPitch      = dbl(turfStart, "Pitch", 1.0);
		turfCaptureSoundCompleteName    = str(turfDone, "Name", "UI_TOAST_CHALLENGE_COMPLETE");
		turfCaptureSoundCompleteVolume  = dbl(turfDone, "Volume", 1.0);
		turfCaptureSoundCompletePitch   = dbl(turfDone, "Pitch", 1.0);
		turfCaptureSoundFailedName      = str(turfFailed, "Name", "ENTITY_VILLAGER_NO");
		turfCaptureSoundFailedVolume    = dbl(turfFailed, "Volume", 1.0);
		turfCaptureSoundFailedPitch     = dbl(turfFailed, "Pitch", 1.0);
		turfCaptureSoundTickName        = str(turfTick, "Name", "BLOCK_NOTE_BLOCK_HAT");
		turfCaptureSoundTickVolume      = dbl(turfTick, "Volume", 0.3);
		turfCaptureSoundTickPitch       = dbl(turfTick, "Pitch", 1.8);
		turfCaptureSoundUnclaimedName   = str(turfUnclaimed, "Name", "ENTITY_ENDER_DRAGON_GROWL");
		turfCaptureSoundUnclaimedVolume = dbl(turfUnclaimed, "Volume", 0.5);
		turfCaptureSoundUnclaimedPitch  = dbl(turfUnclaimed, "Pitch", 1.5);

		// turf contribution — points awarded to Member.contribution for turf activity. The gang module
		// persists contribution already; values can later drive a weighted payout of gang turf income.
		NodeReader turfContribution       = section(turf, "Contribution", report);
		NodeReader turfContributionPoints = section(turfContribution, "Points", report);
		turfContributionDefenderPresenceTick = dbl(turfContributionPoints, "Defender_Presence_Tick", 0.5);
		turfContributionAttackerPresenceTick = dbl(turfContributionPoints, "Attacker_Presence_Tick", 1.0);
		turfContributionCaptureCompleteBonus = dbl(turfContributionPoints, "Capture_Complete_Bonus", 50.0);
		turfContributionDefenseSuccessBonus  = dbl(turfContributionPoints, "Defense_Success_Bonus", 25.0);

		// signs - legacy header aliases, e.g. "<prefix>weapon-buy" rewrites onto "<prefix>item-buy" plus a
		// "weapon:" line-3 definition prefix, so a sign placed before this stream keeps working once Bartizan
		// publishes the matching item vocabulary
		NodeReader signs  = section(root, "Signs", report);
		NodeReader legacy = section(signs, "Legacy_Aliases", report);

		signsLegacyWeaponBuy    = str(legacy, "Weapon_Buy", "item-buy:weapon");
		signsLegacyWeaponSell   = str(legacy, "Weapon_Sell", "item-sell:weapon");
		signsLegacyAmmoBuy      = str(legacy, "Ammo_Buy", "item-buy:ammo");
		signsLegacyAmmoSell     = str(legacy, "Ammo_Sell", "item-sell:ammo");
		signsLegacyWearableBuy  = str(legacy, "Wearable_Buy", "item-buy:wearable");
		signsLegacyWearableSell = str(legacy, "Wearable_Sell", "item-sell:wearable");

		if (!report.isEmpty()) report.log(log);

		addEachFieldReflection();
		convertToPlaceholder();
	}

	private void addEachFieldReflection() {
		Field[] fields = this.getClass().getDeclaredFields();

		for (Field field : fields) {
			// only static fields are exposed via the placeholder map; skip instance fields like fileHandler
			if (!Modifier.isStatic(field.getModifiers())) continue;

			field.setAccessible(true);
			try {
				Object value = field.get(null);

				settingsMap.put(field.getName(), value);
			} catch (IllegalAccessException exception) {
				log.error(exception);
			}
		}

		// need to remove the map to show the other values separately
		settingsMap.remove("settingsMap");
		settingsMap.remove("settingsPlaceholder");
		settingsMap.remove("settings");
	}

	private void convertToPlaceholder() {
		for (Map.Entry<String, Object> entry : settingsMap.entrySet()) {
			String key     = entry.getKey();
			String replace = key.replaceAll("(?<=[a-z])(?=[A-Z])", "_");
			String lower   = replace.toLowerCase();

			Object value = entry.getValue();

			settingsPlaceholder.put(lower, value);
		}
	}

}

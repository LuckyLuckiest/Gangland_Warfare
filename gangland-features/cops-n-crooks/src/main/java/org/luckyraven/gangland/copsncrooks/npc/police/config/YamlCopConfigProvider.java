package org.luckyraven.gangland.copsncrooks.npc.police.config;

import com.cryptomorin.xseries.XMaterial;
import lombok.CustomLog;
import lombok.Getter;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopRole.Gear;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopRole.Kit;
import org.luckyraven.gangland.npc.FieldCareSettings;
import org.luckyraven.gangland.npc.RetreatSettings;
import org.luckyraven.gangland.npc.TacticsConfig;
import org.luckyraven.gangland.npc.radio.RadioSettings;
import org.luckyraven.keystone.npc.NpcDifficulty;
import org.luckyraven.keystone.npc.NpcFanPlacement;
import org.luckyraven.keystone.npc.NpcMeleeProfile;
import org.luckyraven.keystone.item.ItemParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.MappingNode;
import org.luckyraven.keystone.persistence.config.NodeReader;
import org.luckyraven.keystone.persistence.config.Severity;
import org.luckyraven.keystone.persistence.config.SourceLocation;

import java.util.*;

/**
 * Reads cop configuration from a positional {@link NodeReader}.
 * <p>
 * Armor and weapon-pool entries are resolved through the shared {@link ItemParser} so that custom item syntax
 * ({@code weapon:rifle}, {@code LEATHER_HELMET\{color=blue\}}, etc.) is supported in addition to plain vanilla material
 * names. Cop-count scaling and the Count/Behaviour/Spawn/Pursuit/Return/Navigation knobs come from {@link CopSettings},
 * whose implementation reads them from the same cops.yml.
 */
@CustomLog
public class YamlCopConfigProvider implements CopConfigProvider {

	/**
	 * Code defaults for a cops.yml with no Tactics blocks (a 0.11 copy is never replaced on upgrade): Cops.Tactics
	 * falls back to a 270-degree arc, and a tier with no Tactics block of its own, under a file with no Cops.Tactics
	 * either, takes its decided arc here (Lieutenant 200, SWAT 270, Military 330). An operator's Cops.Tactics always
	 * wins over these.
	 */
	static final TacticsConfig        COP_TACTICS_DEFAULT = new TacticsConfig(TacticsConfig.DEFAULT.engagement(), 270.0);
	static final Map<Integer, Double> TIER_ARC_DEFAULTS   = Map.of(3, 200.0, 4, 270.0, 5, 330.0);

	/**
	 * The dispatch-origin lines and the once-per-chase Handoff / Post_Up lines that must never be swallowed by the player
	 * gap (Ruling R43, T26): added in code so an older cops.yml Priority list is covered too. 0.21.2 (T-571): the cop
	 * report said right after Dispatch_Wanted, and the silent officer's one-shot check-in and scene lines.
	 */
	static final Set<String> DISPATCH_PRIORITY = Set.of("Dispatch_En_Route", "Wipe_Refill", "Handoff", "Post_Up",
	                                                    "Most_Wanted", "Officer_Report", "Radio_Check",
	                                                    "Officer_Missing", "Scene_Found", "Scene_Suspect", "Scene_Clear");

	/** One-shot breach and standoff lines: a server's Priority list must never silence them either. */
	static final Set<String> ONE_SHOT_PRIORITY = Set.of("Stack_Up", "Breach", "Flashbang", "Negotiate",
			"Surrender_Accepted", "Standoff", "Standoff_Over");
	/** 0.23.0: the K9 lines that must never be swallowed by the player gap, added in code like the sets above. */
	static final Set<String> K9_PRIORITY = Set.of("K9_Found", "K9_Overdue", "K9_Down");
	/** 0.23.0: the chopper going down is never swallowed by the player gap either. */
	static final Set<String> CHOPPER_PRIORITY = Set.of("Chopper_Down");
	/** 0.24.0: the one-shot lines of a car chase and an arrest, never swallowed by the player gap either. */
	static final Set<String> ARREST_PRIORITY = Set.of("Spikes_Hit", "Out_Of_Car", "In_Custody");

	/**
	 * Code default for a cop_roles.yml with no Squad_Composition block (or no such file): roles are on, filled in this
	 * order per wanted level from the {@link #builtInRoles built-in catalogue}. A Commander leads from level 3; Assault
	 * comes last, so backup and extra cops past the list are Assault.
	 */
	static final Map<Integer, List<String>> COMPOSITION_DEFAULTS = Map.of(
			1, List.of("Pointman", "Assault"),
			2, List.of("Pointman", "Assault", "Assault"),
			3, List.of("Commander", "Pointman", "Defender", "Marksman", "Assault"),
			4, List.of("Commander", "Pointman", "Defender", "Marksman", "Medic", "Assault"));

	/** The built-in roles' leather dyes (the vanilla dye colours). */
	private static final Color RED   = Color.fromRGB(0xB02E26);
	private static final Color WHITE = Color.fromRGB(0xF9FFFE);
	private static final Color GREEN = Color.fromRGB(0x5E7C16);
	private static final Color BLUE  = Color.fromRGB(0x3C44AA);
	private static final Color BLACK = Color.fromRGB(0x1D1D21);

	private final Map<Integer, CopTierConfig> tiers;
	private final Map<Integer, Integer>       copsPerWantedLevel;

	@Getter
	private final int    maxCopsPerPlayer;
	@Getter
	private final int    aiTickRate;
	@Getter
	private final int    spawnCheckRate;
	@Getter
	private final double cuffRadius;
	@Getter
	private final int    maxCuffAttempts;
	@Getter
	private final int    cuffCooldownTicks;
	@Getter
	private final double alertRange;
	@Getter
	private final double combatRange;
	@Getter
	private final int    attackCooldownTicks;

	// Spawn settings
	@Getter
	private final double minSpawnDistance;
	@Getter
	private final double maxSpawnDistance;
	@Getter
	private final double phase1MinDistance;
	@Getter
	private final double spawnRadiusShrinkStep;
	@Getter
	private final int    verticalSearchRange;
	@Getter
	private final int    spawnYOffset;
	@Getter
	private final double maxSpawnYDiff;
	@Getter
	private final double spawnerMaxYDiff;
	@Getter
	private final int    minOpenHorizontalSides;
	@Getter
	private final double spawnerPreferenceRadius;
	@Getter
	private final double visibilityCheckDistance;
	@Getter
	private final int    spawnPhase1Attempts;
	@Getter
	private final int    spawnPhase2Attempts;

	// Navigation settings
	@Getter
	private final int    navigationRecalculationTicks;
	@Getter
	private final int    stuckCheckIntervalTicks;
	@Getter
	private final int    maxStuckChecks;
	@Getter
	private final int    maxHopelessStuckChecks;
	@Getter
	private final double hopelessCloseThreshold;
	@Getter
	private final double minProgressDistance;
	@Getter
	private final double rangedMinDistance;
	@Getter
	private final double rangedMaxDistance;
	@Getter
	private final int    minRepathAfterLossTicks;

	// Pursuit leash settings
	@Getter
	private final double pursuitMaxDistance;
	@Getter
	private final int    pursuitMaxTicks;

	// Return / despawn settings
	@Getter
	private final int    maxReturnTicks;
	@Getter
	private final int    returnWatchedCapSeconds;
	@Getter
	private final double stationArrivalDistance;

	// Misc
	@Getter
	private final double guardRadius;

	// Squad tactics / melee / radio / backup (phase H12)
	@Getter
	private final NpcMeleeProfile meleeProfile;
	private final TacticsConfig   tacticsDefault;
	@Getter
	private final RadioSettings   radioSettings;
	@Getter
	private final BackupSettings  backupSettings;
	@Getter
	private final CheckInSettings checkInSettings;
	@Getter
	private final RegroupSettings regroupSettings;
	@Getter
	private final ShotNoiseSettings shotNoiseSettings;
	@Getter
	private final RetreatSettings retreatSettings;
	@Getter
	private final CopNames        names;
	@Getter
	private final StuckSettings   stuckSettings;
	@Getter
	private final FieldCareSettings fieldCareSettings;
	@Getter
	private final DispatchSettings  dispatchSettings;
	@Getter
	private final BreatherSettings  breatherSettings;
	@Getter
	private final HandoffSettings   handoffSettings;
	@Getter
	private final PerimeterSettings perimeterSettings;
	@Getter
	private final StandoffSettings  standoffSettings; // 0.21.0
	@Getter
	private final BreachSettings    breachSettings; // 0.21.0
	@Getter
	private final PatrolSettings    patrolSettings;
	@Getter
	private final WarningSettings   warningSettings;
	@Getter
	private final PullOverSettings  pullOverSettings;
	@Getter
	private final TrackerSettings   trackerSettings;
	@Getter
	private final SirenSettings     sirenSettings;
	@Getter
	private final ScannerSettings   scannerSettings;
	@Getter
	private final SightSettings     sightSettings;
	@Getter
	private final OverwatchSettings overwatchSettings;
	@Getter
	private final ScannerMapSettings scannerMapSettings;
	@Getter
	private final DisguiseSettings  disguiseSettings;
	@Getter
	private final boolean           lookoutEnabled;
	// 0.23.0 heavy units: explicit getters below. The short field names keep PlainAccessorsTest's pinned count of
	// Lombok-style plain accessors (64) unchanged.
	private final K9Settings        k9;
	private final ChopperSettings   chopper;
	private final MountedSettings   mounted;
	private final PoliceCarSettings policeCars;

	// Roles (phase H13): the composition per wanted level; empty with roles off
	private final TreeMap<Integer, List<CopRole>> compositions = new TreeMap<>();
	// the '@<tier id>' of each composition entry, parallel to compositions; 0 = the star's own tier
	private final TreeMap<Integer, List<Integer>> squadTiers = new TreeMap<>();

	/** {@link #YamlCopConfigProvider(NodeReader, NodeReader, ConfigReport, CopSettings, ItemParser)} with no roles file. */
	public YamlCopConfigProvider(NodeReader copsReader, ConfigReport report,
	                             @Nullable CopSettings copSettings, @Nullable ItemParser itemParser) {
		this(copsReader, null, report, copSettings, itemParser);
	}

	/**
	 * Primary positional-config constructor.
	 *
	 * @param copsReader positional reader over the cops.yml root mapping
	 * @param rolesReader positional reader over the copsncrooks/cop_roles.yml root mapping; {@code null} (no file) gives the
	 * 		built-in roles and compositions
	 * @param report issue collector drained by the enclosing loader
	 * @param copSettings cop-count-per-wanted-level provider (may be {@code null})
	 * @param itemParser item parser for weapon pool and armor entries (may be {@code null})
	 */
	public YamlCopConfigProvider(NodeReader copsReader, @Nullable NodeReader rolesReader, ConfigReport report,
	                             @Nullable CopSettings copSettings, @Nullable ItemParser itemParser) {
		this.tiers              = new LinkedHashMap<>();
		this.copsPerWantedLevel = new LinkedHashMap<>();

		this.maxCopsPerPlayer    = copSettings != null ? copSettings.getMaxCopsPerPlayer() : 8;
		this.aiTickRate          = copSettings != null ? copSettings.getAiTickRate() : 10;
		this.spawnCheckRate      = copSettings != null ? copSettings.getSpawnCheckRate() : 40;
		this.cuffRadius          = copSettings != null ? copSettings.getCuffRadius() : 3.0;
		this.maxCuffAttempts     = copSettings != null ? copSettings.getMaxCuffAttempts() : 3;
		this.cuffCooldownTicks   = copSettings != null ? copSettings.getCuffCooldownTicks() : 100;
		this.alertRange          = copSettings != null ? copSettings.getAlertRange() : 40.0;
		this.combatRange         = copSettings != null ? copSettings.getCombatRange() : 4.0;
		this.attackCooldownTicks = copSettings != null ? copSettings.getAttackCooldownTicks() : 20;

		this.minSpawnDistance        = copSettings != null ? copSettings.getMinSpawnDistance() : 10.0;
		this.maxSpawnDistance        = copSettings != null ? copSettings.getMaxSpawnDistance() : 50.0;
		this.phase1MinDistance       = copSettings != null ? copSettings.getPhase1MinDistance() : 30.0;
		this.spawnRadiusShrinkStep   = copSettings != null ? copSettings.getSpawnRadiusShrinkStep() : 5.0;
		this.verticalSearchRange     = copSettings != null ? copSettings.getVerticalSearchRange() : 10;
		this.spawnYOffset            = copSettings != null ? copSettings.getSpawnYOffset() : 0;
		this.maxSpawnYDiff           = copSettings != null ? copSettings.getMaxSpawnYDiff() : 4.0;
		this.spawnerMaxYDiff         = copSettings != null ? copSettings.getSpawnerMaxYDiff() : 16.0;
		this.minOpenHorizontalSides  = copSettings != null ? copSettings.getMinOpenHorizontalSides() : 2;
		this.spawnerPreferenceRadius = copSettings != null ? copSettings.getSpawnerPreferenceRadius() : 80.0;
		this.visibilityCheckDistance = copSettings != null ? copSettings.getVisibilityCheckDistance() : 48.0;
		this.spawnPhase1Attempts     = copSettings != null ? copSettings.getSpawnPhase1Attempts() : 20;
		this.spawnPhase2Attempts     = copSettings != null ? copSettings.getSpawnPhase2Attempts() : 15;

		this.navigationRecalculationTicks = copSettings != null ? copSettings.getNavigationRecalculationTicks() : 10;
		this.stuckCheckIntervalTicks      = copSettings != null ? copSettings.getStuckCheckIntervalTicks() : 5;
		this.maxStuckChecks               = copSettings != null ? copSettings.getMaxStuckChecks() : 3;
		this.maxHopelessStuckChecks       = copSettings != null ? copSettings.getMaxHopelessStuckChecks() : 6;
		this.hopelessCloseThreshold       = copSettings != null ? copSettings.getHopelessCloseThreshold() : 8.0;
		this.minProgressDistance          = copSettings != null ? copSettings.getMinProgressDistance() : 0.75;
		this.rangedMinDistance            = copSettings != null ? copSettings.getRangedMinDistance() : 7.0;
		this.rangedMaxDistance            = copSettings != null ? copSettings.getRangedMaxDistance() : 12.0;
		this.minRepathAfterLossTicks      = copSettings != null ? copSettings.getMinRepathAfterLossTicks() : 2;

		this.pursuitMaxDistance = copSettings != null ? copSettings.getPursuitMaxDistance() : 80.0;
		this.pursuitMaxTicks    = copSettings != null ? copSettings.getPursuitMaxTicks() : 120;

		this.maxReturnTicks         = copSettings != null ? copSettings.getMaxReturnTicks() : 600;
		this.stationArrivalDistance = copSettings != null ? copSettings.getStationArrivalDistance() : 3.0;

		this.guardRadius = copSettings != null ? copSettings.getGuardRadius() : 5.0;

		MappingNode copsSection = copsReader.get("Cops").asMapping().required().orNull();
		NodeReader  cops        = copsSection != null ? NodeReader.of(copsSection, report) : null;

		// 0.15.1: these blocks moved here from settings.yml and are read by CopSettings (GanglandCopSettings), not by
		// this parser; touching them keeps the unknown-key sweep quiet
		if (cops != null) {
			for (String moved : List.of("Count", "Behaviour", "Spawn", "Pursuit", "Return", "Navigation")) {
				cops.get(moved);
			}
		}

		this.meleeProfile   = parseMeleeProfile(cops, report);
		this.tacticsDefault = parseTacticsDefault(cops, report);
		this.radioSettings  = parseRadioSettings(cops, report);
		this.backupSettings = parseBackupSettings(cops, report);
		this.checkInSettings = parseCheckInSettings(cops, report);
		this.regroupSettings = parseRegroupSettings(cops, report);
		this.shotNoiseSettings = parseShotNoiseSettings(cops, report);
		MappingNode retreatSection = sectionOf(cops, "Retreat");
		this.retreatSettings = RetreatSettings.read(retreatSection != null ? NodeReader.of(retreatSection, report) : null,
		                                            report, RetreatSettings.DEFAULT);
		this.names = parseNames(cops, report);
		MappingNode stuckSection = sectionOf(cops, "Stuck");
		this.stuckSettings = StuckSettings.read(stuckSection != null ? NodeReader.of(stuckSection, report) : null);
		MappingNode careSection = sectionOf(cops, "Field_Care");
		this.fieldCareSettings = FieldCareSettings.read(careSection != null ? NodeReader.of(careSection, report) : null,
		                                                report, FieldCareSettings.DEFAULT);

		this.dispatchSettings  = parseDispatchSettings(cops, report);
		this.breatherSettings  = parseBreatherSettings(cops, report);
		this.handoffSettings   = parseHandoffSettings(cops, report);
		this.returnWatchedCapSeconds = parseReturnWatchedCap(cops, report);
		this.perimeterSettings = parsePerimeterSettings(cops, report);
		this.standoffSettings  = parseStandoffSettings(cops, report); // 0.21.0
		this.breachSettings    = parseBreachSettings(cops, report); // 0.21.0
		this.patrolSettings    = parsePatrolSettings(cops, report);
		this.warningSettings   = parseWarningSettings(cops, report);
		this.pullOverSettings  = parsePullOverSettings(cops, report);
		this.trackerSettings   = parseTrackerSettings(cops, report);
		this.sirenSettings     = parseSirenSettings(cops, report);
		this.scannerSettings     = parseScannerSettings(cops, report);
		this.sightSettings       = parseSightSettings(cops, report);
		this.overwatchSettings   = parseOverwatchSettings(cops, report);
		this.scannerMapSettings  = parseScannerMapSettings(cops, report);
		this.disguiseSettings    = parseDisguiseSettings(cops, report);
		this.k9                  = parseK9Settings(cops, report);
		this.chopper             = parseChopperSettings(cops, report);
		this.mounted             = parseMountedSettings(cops, report);
		this.policeCars          = parsePoliceCarSettings(cops, report);
		this.lookoutEnabled      = parseLookoutEnabled(cops, report);

		loadTiers(cops, report, itemParser);
		loadRoles(rolesReader, report, itemParser);
		buildCopsPerWantedLevel(copSettings);
	}

	@Override
	public CopTierConfig getTierConfig(int tier) {
		int clampedTier = Math.min(tier, getMaxTier());
		return tiers.getOrDefault(clampedTier, tiers.get(getMaxTier()));
	}

	@Override
	public int getMaxTier() {
		return tiers.keySet()
				.stream().mapToInt(Integer::intValue).max().orElse(1);
	}

	@Override
	public Map<Integer, Integer> getCopsPerWantedLevel() {
		return Collections.unmodifiableMap(copsPerWantedLevel);
	}

	@Override
	public List<Integer> getSquadTiers(int wantedLevel) {
		Map.Entry<Integer, List<Integer>> entry = squadTiers.floorEntry(wantedLevel);
		return entry != null ? entry.getValue() : List.of();
	}

	@Override
	public @Nullable List<CopRole> getSquadComposition(int wantedLevel) {
		Map.Entry<Integer, List<CopRole>> entry = compositions.floorEntry(wantedLevel);
		return entry != null ? entry.getValue() : null;
	}

	/**
	 * The built-in role catalogue: what a server without copsncrooks/cop_roles.yml gets, and what a {@code Roles.<Name>} entry
	 * of the same name is read over. Each role's retreat threshold is laid over {@code retreat} ({@code Cops.Retreat}).
	 * Each role keeps its identity piece (a dyed leather or gold helmet, the Medic's apple, the Defender's shield) on
	 * every tier; its tier kits carry the armour and the gun up the levels (Lieutenant chain/iron, SWAT iron/diamond,
	 * Military diamond/netherite). Only leather takes a dye, so a role-coloured piece stays leather and glints from SWAT
	 * up. The shipped cop_roles.yml spells out exactly this.
	 */
	public static Map<String, CopRole> builtInRoles(RetreatSettings retreat) {
		Map<String, CopRole> roles = new LinkedHashMap<>();
		// front and centre, close in; leads (radio voice) whenever no Commander is on the squad. Blue leather, a rifle
		roles.put("Pointman", new CopRole("Pointman", "Pointman", NpcFanPlacement.CENTER, 4.0, 8.0, 1.0, 1, null, 1.0,
		                                  0, null, 0, 60, false, false, "&e", "\u27A4",
		                                  kit(List.of("rifle"), leather(Material.LEATHER_HELMET, BLUE),
		                                      leather(Material.LEATHER_CHESTPLATE, BLUE), null, null, null),
		                                  tierBodies(glint(Material.LEATHER_HELMET, BLUE), null, List.of("steyr_aug"),
		                                             List.of("steyr_aug"))));
		// the fan's ends, pushing and strafing wide. A black balaclava over chainmail, an MP5
		roles.put("Assault", new CopRole("Assault", "Assault", NpcFanPlacement.FLANK, 5.0, 9.0, 1.0, 0, 20.0, 1.0, 0,
		                                 retreatAt(retreat, 0.25), 0, 60, false, false, "&4", "\u2694",
		                                 kit(List.of("mp5"), leather(Material.LEATHER_HELMET, BLACK),
		                                     piece(Material.CHAINMAIL_CHESTPLATE), piece(Material.CHAINMAIL_LEGGINGS),
		                                     null, null),
		                                 tierBodies(glint(Material.LEATHER_HELMET, BLACK), null,
		                                            List.of("steyr_aug"), List.of("golden_ak47"))));
		// holds the centre post up front behind a shield that takes half of every hit from the front; the heaviest
		// armour of the squad, a shotgun
		roles.put("Defender", new CopRole("Defender", "Defender", NpcFanPlacement.CENTER, 4.0, 7.0, 1.5, 0, 0.0, 1.0,
		                                  0, retreatAt(retreat, 0.15), 0.5, 60, false, false, "&9", "\u26E8",
		                                  kit(List.of("shotgun"), piece(Material.IRON_HELMET),
		                                      piece(Material.IRON_CHESTPLATE), piece(Material.IRON_LEGGINGS),
		                                      piece(Material.IRON_BOOTS), piece(Material.SHIELD)),
		                                  Map.of(4, kit(null, piece(Material.DIAMOND_HELMET),
		                                                piece(Material.DIAMOND_CHESTPLATE),
		                                                piece(Material.DIAMOND_LEGGINGS), null, null),
		                                         5, kit(List.of("sawn_off", "shotgun"), piece(Material.DIAMOND_HELMET),
		                                                piece(Material.NETHERITE_CHESTPLATE),
		                                                piece(Material.NETHERITE_LEGGINGS),
		                                                piece(Material.DIAMOND_BOOTS), null))));
		// far behind the fan (band clamped under the weapon's reach at spawn: scout 100, awp 120), slower but surer
		// shots. A green ghillie: hood and leggings stay leather on every tier
		roles.put("Marksman", new CopRole("Marksman", "Marksman", NpcFanPlacement.ANY, 22.0, 32.0, 1.0, 0, null, 0.6,
		                                  1, retreatAt(retreat, 0.4), 0, 60, false, false, "&2", "\u2316",
		                                  kit(List.of("scout"), leather(Material.LEATHER_HELMET, GREEN),
		                                      leather(Material.LEATHER_CHESTPLATE, GREEN),
		                                      leather(Material.LEATHER_LEGGINGS, GREEN),
		                                      leather(Material.LEATHER_BOOTS, GREEN), null),
		                                  Map.of(3, kit(null, null, piece(Material.IRON_CHESTPLATE), null,
		                                                piece(Material.CHAINMAIL_BOOTS), null),
		                                         4, kit(null, glint(Material.LEATHER_HELMET, GREEN),
		                                                piece(Material.DIAMOND_CHESTPLATE),
		                                                glint(Material.LEATHER_LEGGINGS, GREEN),
		                                                piece(Material.IRON_BOOTS), null),
		                                         5, kit(List.of("awp"), glint(Material.LEATHER_HELMET, GREEN),
		                                                piece(Material.NETHERITE_CHESTPLATE),
		                                                glint(Material.LEATHER_LEGGINGS, GREEN),
		                                                piece(Material.DIAMOND_BOOTS), null))));
		// patches up hurt squad mates. Red cap and white leather (the cap and boots stay on every tier), a golden apple
		// in the off hand, the weakest gun of the squad: an MP5 at Military, under every other role's
		roles.put("Medic", new CopRole("Medic", "Medic", NpcFanPlacement.CENTER, 8.0, 12.0, 1.0, 0, null, 1.0, 0,
		                               retreatAt(retreat, 0.5), 0, 60, true, false, "&c", "\u271A",
		                               kit(List.of("pistol"), leather(Material.LEATHER_HELMET, RED),
		                                   leather(Material.LEATHER_CHESTPLATE, WHITE),
		                                   leather(Material.LEATHER_LEGGINGS, WHITE),
		                                   leather(Material.LEATHER_BOOTS, WHITE), piece(Material.GOLDEN_APPLE)),
		                               Map.of(3, kit(List.of("revolver"), null, piece(Material.IRON_CHESTPLATE),
		                                             piece(Material.CHAINMAIL_LEGGINGS), null, null),
		                                      4, kit(List.of("mp5"), glint(Material.LEATHER_HELMET, RED),
		                                             piece(Material.DIAMOND_CHESTPLATE),
		                                             piece(Material.IRON_LEGGINGS), glint(Material.LEATHER_BOOTS, WHITE),
		                                             null),
		                                      5, kit(List.of("mp5"), glint(Material.LEATHER_HELMET, RED),
		                                             piece(Material.NETHERITE_CHESTPLATE),
		                                             piece(Material.DIAMOND_LEGGINGS),
		                                             glint(Material.LEATHER_BOOTS, WHITE), null))));
		// leads from the rear of the band; the squad falls back briefly when it goes down. A gold helmet, a revolver
		roles.put("Commander", new CopRole("Commander", "Commander", NpcFanPlacement.ANY, 10.0, 14.0, 1.0, 2, null,
		                                   1.0, 0, retreatAt(retreat, 0.4), 0, 60, false, true, "&6", "\u2605",
		                                   kit(List.of("revolver"), new Gear(Material.GOLDEN_HELMET, null, true),
		                                       piece(Material.IRON_CHESTPLATE), piece(Material.CHAINMAIL_LEGGINGS),
		                                       null, null),
		                                   tierBodies(null, null, null, List.of("golden_ak47"))));
		return roles;
	}

	private static Gear piece(Material material) {
		return new Gear(material, null, false);
	}

	private static Gear leather(Material material, Color color) {
		return new Gear(material, color, false);
	}

	/** A dyed leather piece with an enchantment glint: a role colour at SWAT and Military. */
	private static Gear glint(Material material, Color color) {
		return new Gear(material, color, true);
	}

	private static Kit kit(@Nullable List<String> guns, @Nullable Gear helmet, @Nullable Gear chestplate,
	                       @Nullable Gear leggings, @Nullable Gear boots, @Nullable Gear offHand) {
		return new Kit(guns, List.of(), helmet, chestplate, leggings, boots, offHand);
	}

	/**
	 * The common body armour per gun tier (3 chain/iron, 4 iron/diamond, 5 diamond/netherite) and its guns;
	 * {@code cap} is the helmet at 4 and 5 ({@code null}: the role's own).
	 */
	private static Map<Integer, Kit> tierBodies(@Nullable Gear cap, @Nullable List<String> guns3,
	                                            @Nullable List<String> guns4, @Nullable List<String> guns5) {
		return Map.of(3, kit(guns3, null, piece(Material.IRON_CHESTPLATE), piece(Material.CHAINMAIL_LEGGINGS),
		                     piece(Material.CHAINMAIL_BOOTS), null),
		              4, kit(guns4, cap, piece(Material.DIAMOND_CHESTPLATE), piece(Material.IRON_LEGGINGS),
		                     piece(Material.IRON_BOOTS), null),
		              5, kit(guns5, cap, piece(Material.NETHERITE_CHESTPLATE), piece(Material.DIAMOND_LEGGINGS),
		                     piece(Material.DIAMOND_BOOTS), null));
	}

	private static RetreatSettings retreatAt(RetreatSettings retreat, double healthFraction) {
		return new RetreatSettings(retreat.enabled(), healthFraction, retreat.radius());
	}

	/**
	 * {@code Roles} (copsncrooks/cop_roles.yml) read over {@link #builtInRoles}, then {@code Squad_Composition} (or
	 * {@link #COMPOSITION_DEFAULTS} without one). {@code Roles_Enabled: false} turns roles off. No file: the built-ins.
	 */
	private void loadRoles(@Nullable NodeReader file, ConfigReport report, @Nullable ItemParser itemParser) {
		if (file != null && !file.get("Roles_Enabled").asBool().orDefault(true)) {
			// read but unused: switching roles off must not turn the shipped blocks into unknown keys
			file.get("Roles");
			file.get("Squad_Composition");
			return;
		}

		Map<String, CopRole> roles        = builtInRoles(retreatSettings);
		MappingNode          rolesSection = file == null ? null : file.get("Roles").asMapping().orNull();
		if (rolesSection != null) {
			NodeReader rolesReader = NodeReader.of(rolesSection, report);
			for (String name : rolesReader.keys()) {
				MappingNode roleNode = rolesReader.get(name).asMapping().required().orNull();
				if (roleNode == null) continue;
				CopRole base = roles.getOrDefault(name, new CopRole(name, name, NpcFanPlacement.ANY, null, null, 1.0, 0,
				                                                    null, 1.0, 0, null, 0, 60, false, false, "", "",
				                                                    Kit.EMPTY, Map.of()));
				roles.put(name, readRole(NodeReader.of(roleNode, report), report, base, itemParser));
			}
		}

		MappingNode compositionSection = file == null ? null : file.get("Squad_Composition").asMapping().orNull();
		if (compositionSection == null) {
			COMPOSITION_DEFAULTS.forEach((level, names) -> {
				compositions.put(level, names.stream().map(roles::get).toList());
				squadTiers.put(level, Collections.nCopies(names.size(), 0));
			});
			return;
		}

		NodeReader composition = NodeReader.of(compositionSection, report);
		for (String key : composition.keys()) {
			NodeReader.NodeAccess access = composition.get(key);
			int                   level;
			try {
				level = Integer.parseInt(key.trim());
			} catch (NumberFormatException e) {
				report.add(Severity.WARNING, locationOf(access, composition), "Squad_Composition." + key,
				           "wanted level '" + key + "' is not a number, skipped", "config.type");
				continue;
			}

			List<CopRole> list    = new ArrayList<>();
			List<Integer> tierIds = new ArrayList<>();
			for (String entry : access.asList().ofStrings().orEmpty()) {
				// "<Role>" or "<Role>@<tier id>": the tier a slot is spawned at instead of the star's own
				String name   = entry;
				int    tierId = 0;
				int    at     = entry != null ? entry.indexOf('@') : -1;
				if (at >= 0) {
					name = entry.substring(0, at);
					String rawTier = entry.substring(at + 1).trim();
					try {
						tierId = Integer.parseInt(rawTier);
					} catch (NumberFormatException e) {
						tierId = -1;
					}
					if (!tiers.containsKey(tierId)) {
						report.add(Severity.WARNING, locationOf(access, composition), "Squad_Composition." + key,
						           "unknown tier '" + rawTier + "' in '" + entry + "', the star's own tier is used",
						           "config.unknown_tier");
						tierId = 0;
					}
				}
				CopRole role = name != null ? roles.get(name.trim()) : null;
				if (role != null) {
					list.add(role);
					tierIds.add(tierId);
				}
				else report.add(Severity.WARNING, locationOf(access, composition), "Squad_Composition." + key,
				                "unknown role '" + name + "' skipped (not under Roles or built in)",
				                "config.unknown_role");
			}
			if (!list.isEmpty()) {
				compositions.put(level, List.copyOf(list));
				squadTiers.put(level, List.copyOf(tierIds));
			}
		}
	}

	/** One {@code Roles.<Name>} entry, each absent or invalid key keeping {@code base}'s value. */
	private CopRole readRole(NodeReader role, ConfigReport report, CopRole base, @Nullable ItemParser itemParser) {
		NpcFanPlacement placement = base.placement();
		String          rawPlacement = role.get("Fan_Placement").asString().orNull();
		if (rawPlacement != null) {
			try {
				placement = NpcFanPlacement.valueOf(rawPlacement.trim().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException e) {
				report.add(Severity.WARNING, locationOf(role.get("Fan_Placement"), role), "Fan_Placement",
				           "unknown Fan_Placement '" + rawPlacement + "' (ANY, CENTER or FLANK), ignored",
				           "config.enum");
			}
		}

		MappingNode     retreatNode = role.get("Retreat").asMapping().orNull();
		RetreatSettings retreat     = retreatNode == null ? base.retreat()
		                              : RetreatSettings.read(NodeReader.of(retreatNode, report), report,
		                                                     base.retreat() != null ? base.retreat() : retreatSettings);

		MappingNode displayNode = role.get("Display").asMapping().orNull();
		NodeReader  display     = displayNode != null ? NodeReader.of(displayNode, report) : null;

		Map<Integer, Kit> tierKits  = new HashMap<>(base.tierKits());
		MappingNode       tiersNode = role.get("Tiers").asMapping().orNull();
		if (tiersNode != null) {
			NodeReader tiersReader = NodeReader.of(tiersNode, report);
			for (String key : tiersReader.keys()) {
				Integer     number  = tierNumber(key);
				MappingNode kitNode = tiersReader.get(key).asMapping().required().orNull();
				if (number == null) {
					report.add(Severity.WARNING, locationOf(tiersReader.get(key), tiersReader), "Tiers." + key,
					           "unknown tier '" + key + "' (a level number or a cops.yml tier Display_Name), skipped",
					           "config.unknown_tier");
				} else if (!tiers.isEmpty() && !tiers.containsKey(number)) {
					report.add(Severity.WARNING, locationOf(tiersReader.get(key), tiersReader), "Tiers." + key,
					           "tier " + number + " is not declared in cops.yml, skipped", "config.unknown_tier");
				} else if (kitNode != null) {
					tierKits.merge(number, readKit(NodeReader.of(kitNode, report), report, itemParser),
					               (old, read) -> read.over(old));
				}
			}
		}

		Double rangedMin = optionalDouble(role, "Ranged_Min_Distance", 0, 64, base.rangedMin());
		Double rangedMax = optionalDouble(role, "Ranged_Max_Distance", 0, 64, base.rangedMax());
		if ((rangedMin == null) != (rangedMax == null)) {
			report.add(Severity.WARNING, locationOf(role.get(rangedMin != null ? "Ranged_Min_Distance"
			                                                                   : "Ranged_Max_Distance"), role),
			           rangedMin != null ? "Ranged_Min_Distance" : "Ranged_Max_Distance",
			           "a firing band needs both Ranged_Min_Distance and Ranged_Max_Distance and this role has no " +
			           "base band: the settings.yml band is used", "config.incomplete_band");
			// store neither, so the role is classified (CopRadio#kindOf) by the band that is actually applied
			rangedMin = null;
			rangedMax = null;
		}

		return new CopRole(base.name(),
		                   display == null ? base.displayName()
		                                   : display.get("Name").asString().orDefault(base.displayName()),
		                   placement,
		                   rangedMin, rangedMax,
		                   role.get("Health_Multiplier").asDouble().min(0.1).max(10).orDefault(base.healthMultiplier()),
		                   role.get("Leader_Priority").asInt().orDefault(base.leaderPriority()),
		                   optionalDouble(role, "Strafe_Degrees", 0, 180, base.strafeDegrees()),
		                   role.get("Fire_Rate_Scale").asDouble().min(0.05).max(10).orDefault(base.fireRateScale()),
		                   role.get("Difficulty_Bonus").asInt().min(0).max(3).orDefault(base.difficultyBonus()),
		                   retreat,
		                   role.get("Block_Fraction").asDouble().min(0).max(1).orDefault(base.blockFraction()),
		                   role.get("Block_Cone_Degrees").asDouble().min(0).max(360).orDefault(base.blockConeDegrees()),
		                   role.get("Medic").asBool().orDefault(base.medic()),
		                   role.get("Commander").asBool().orDefault(base.commander()),
		                   display == null ? base.color() : display.get("Color").asString().orDefault(base.color()),
		                   display == null ? base.symbol() : display.get("Symbol").asString().orDefault(base.symbol()),
		                   readKit(role, report, itemParser).over(base.kit()),
		                   tierKits);
	}

	/**
	 * A {@code Weapon_Pool} and a {@code Gear} block. {@code weapon:<name>} entries are the Bartizan guns, any other
	 * entry a vanilla item held when no gun resolves. An absent pool or slot stays unset ({@code null}).
	 */
	private Kit readKit(NodeReader node, ConfigReport report, @Nullable ItemParser itemParser) {
		List<String>    guns  = null;
		List<ItemStack> items = new ArrayList<>();
		if (node.has("Weapon_Pool")) {
			guns = new ArrayList<>();
			for (String entry : node.get("Weapon_Pool").asList().ofStrings().orEmpty()) {
				if (entry == null || entry.isBlank()) continue;
				if (entry.toLowerCase(Locale.ROOT).startsWith("weapon:")) {
					guns.add(entry.substring("weapon:".length()).trim());
				} else {
					ItemStack item = parseItem(entry, itemParser);
					if (item != null) items.add(item);
				}
			}
		}

		MappingNode gearNode = node.get("Gear").asMapping().orNull();
		NodeReader  gear     = gearNode != null ? NodeReader.of(gearNode, report) : null;
		return new Kit(guns, items, readGear(gear, "Helmet", report), readGear(gear, "Chestplate", report),
		               readGear(gear, "Leggings", report), readGear(gear, "Boots", report),
		               readGear(gear, "Off_Hand", report));
	}

	/**
	 * One {@code Gear} slot: a material name, or a block with {@code Material}, {@code Leather_Color} ({@code #RRGGBB}
	 * or {@code R, G, B}) and {@code Glow}. {@code ""} empties the slot; an unknown material is reported and skipped,
	 * and so is a colour on a piece that is not leather.
	 */
	private static @Nullable Gear readGear(@Nullable NodeReader gear, String slot, ConfigReport report) {
		if (gear == null || !gear.has(slot)) return null;

		NodeReader.NodeAccess access = gear.get(slot);
		String                material;
		Color                 color   = null;
		SourceLocation        colorAt = null;
		boolean               glow    = false;
		if (access.node() instanceof MappingNode mapping) {
			NodeReader piece = NodeReader.of(mapping, report);
			material = piece.get("Material").asString().required().orNull();
			glow     = piece.get("Glow").asBool().orDefault(false);
			String rawColor = piece.get("Leather_Color").asString().orNull();
			colorAt = locationOf(piece.get("Leather_Color"), piece);
			if (rawColor != null && (color = parseColor(rawColor)) == null)
				report.add(Severity.WARNING, colorAt, slot + ".Leather_Color",
				           "Leather_Color '" + rawColor + "' is not #RRGGBB or R, G, B, ignored", "config.type");
		} else {
			material = access.asString().orNull();
		}

		if (material == null) return null;
		if (material.isBlank()) return Gear.NONE;
		Material type = Material.matchMaterial(material.trim());
		if (type == null) {
			report.add(Severity.WARNING, locationOf(access, gear), slot,
			           "unknown material '" + material + "', slot left to the tier", "config.enum");
			return null;
		}
		if (color != null && !type.name().startsWith("LEATHER_")) {
			report.add(Severity.WARNING, colorAt, slot + ".Leather_Color",
			           "Leather_Color only applies to LEATHER_* gear, not " + type.name() + ", ignored", "config.type");
			color = null;
		}
		return new Gear(type, color, glow);
	}

	/** {@code #RRGGBB}, {@code RRGGBB} or {@code R, G, B}; {@code null} when it is none of those. */
	static @Nullable Color parseColor(String raw) {
		String text = raw.trim();
		try {
			if (text.contains(",")) {
				String[] parts = text.split(",");
				if (parts.length != 3) return null;
				return Color.fromRGB(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()),
				                     Integer.parseInt(parts[2].trim()));
			}
			return Color.fromRGB(Integer.parseInt(text.startsWith("#") ? text.substring(1) : text, 16));
		} catch (IllegalArgumentException e) { // NumberFormatException, or a channel out of range
			return null;
		}
	}

	/** A {@code Tiers} key: a number, or a cops.yml tier's {@code Display_Name} without colours ({@code Military}). */
	private @Nullable Integer tierNumber(String key) {
		try {
			return Integer.parseInt(key.trim());
		} catch (NumberFormatException ignored) {
			String wanted = key.replace('_', ' ').trim();
			for (CopTierConfig tier : tiers.values()) {
				String plain = ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', tier.displayName()));
				if (plain != null && plain.trim().equalsIgnoreCase(wanted)) return tier.tier();
			}
			return null;
		}
	}

	/** A number that may stay unset: {@code def} when absent or out of {@code [min, max]} (reported). */
	private static @Nullable Double optionalDouble(NodeReader node, String key, double min, double max,
	                                               @Nullable Double def) {
		if (!node.has(key)) return def;
		double value = node.get(key).asDouble().min(min).max(max).orDefault(Double.NaN);
		return Double.isNaN(value) ? def : value;
	}

	private static SourceLocation locationOf(NodeReader.NodeAccess access, NodeReader parent) {
		return access.node() != null ? access.node().location() : parent.mapping().location();
	}

	private static @Nullable MappingNode sectionOf(@Nullable NodeReader cops, String key) {
		return cops == null ? null : cops.get(key).asMapping().orNull();
	}

	private NpcMeleeProfile parseMeleeProfile(@Nullable NodeReader cops, ConfigReport report) {
		NpcMeleeProfile defaults = NpcMeleeProfile.DEFAULT;
		MappingNode meleeSection = sectionOf(cops, "Melee");
		if (meleeSection == null) {
			return new NpcMeleeProfile(defaults.reach(), defaults.approach(), attackCooldownTicks,
			                           defaults.damageSpread(), defaults.edgeDamage());
		}

		NodeReader melee = NodeReader.of(meleeSection, report);
		return new NpcMeleeProfile(
				melee.get("Reach").asDouble().min(0).orDefault(defaults.reach()),
				melee.get("Approach").asDouble().min(0).orDefault(defaults.approach()),
				attackCooldownTicks,
				melee.get("Damage_Spread").asDouble().orDefault(defaults.damageSpread()),
				melee.get("Edge_Damage").asDouble().orDefault(defaults.edgeDamage()));
	}

	private TacticsConfig parseTacticsDefault(@Nullable NodeReader cops, ConfigReport report) {
		MappingNode tacticsSection = sectionOf(cops, "Tactics");
		NodeReader  tactics        = tacticsSection != null ? NodeReader.of(tacticsSection, report) : null;
		return TacticsConfig.read(tactics, report, COP_TACTICS_DEFAULT);
	}

	private RadioSettings parseRadioSettings(@Nullable NodeReader cops, ConfigReport report) {
		MappingNode radioSection = sectionOf(cops, "Radio");
		NodeReader  radio        = radioSection != null ? NodeReader.of(radioSection, report) : null;
		RadioSettings read = RadioSettings.read(radio, report, COP_RADIO_DEFAULTS);

		// Ruling R43: a server's own Priority list replaces the bundled one, but never silences the dispatch lines
		Set<String> priority = new LinkedHashSet<>(read.priority());
		priority.addAll(DISPATCH_PRIORITY);
		priority.addAll(ONE_SHOT_PRIORITY);
		priority.addAll(K9_PRIORITY);
		priority.addAll(CHOPPER_PRIORITY);
		priority.addAll(ARREST_PRIORITY);
		return new RadioSettings(read.enabled(), read.range(), read.targetRange(), read.squadGapMs(), read.playerGapMs(),
		                         read.ackDelayTicks(), read.responderMax(), read.cooldownMs(), priority, read.soundName(),
		                         read.volume(), read.pitch());
	}

	/** {@code Cops.Names}: an absent {@code First_Names} keeps the built-in pool, {@code []} means no first name. */
	private CopNames parseNames(@Nullable NodeReader cops, ConfigReport report) {
		MappingNode namesSection = sectionOf(cops, "Names");
		if (namesSection == null) return CopNames.DEFAULT;

		NodeReader   names  = NodeReader.of(namesSection, report);
		String       format = names.get("Format").asString().orDefault(CopNames.DEFAULT.format());
		List<String> pool   = names.get("First_Names").asList().ofStrings().orNull();
		if (pool == null) return new CopNames(format, CopNames.DEFAULT.firstNames());

		return new CopNames(format, pool.stream().map(String::trim).filter(name -> !name.isEmpty()).toList());
	}

	private BackupSettings parseBackupSettings(@Nullable NodeReader cops, ConfigReport report) {
		BackupSettings defaults     = BackupSettings.DEFAULT;
		MappingNode    backupSection = sectionOf(cops, "Backup");
		if (backupSection == null) return defaults;

		NodeReader backup = NodeReader.of(backupSection, report);
		boolean    enabled   = backup.get("Enabled").asBool().orDefault(defaults.enabled());
		int        extraCops = backup.get("Extra_Cops").asInt().min(0).orDefault(defaults.extraCops());
		long durationTicks = backup.get("Duration_Ticks").asInt().min(0)
				.orDefault((int) (defaults.durationMs() / 50L));
		long cooldownTicks = backup.get("Cooldown_Ticks").asInt().min(0)
				.orDefault((int) (defaults.cooldownMs() / 50L));

		return new BackupSettings(enabled, extraCops, durationTicks * 50L, cooldownTicks * 50L);
	}

	/** 0.23.0 accessors: the parsed {@code Cops.K9}, {@code Cops.Chopper} and {@code Cops.Mounted} blocks. */
	@Override
	public K9Settings getK9Settings() {
		return k9;
	}

	@Override
	public ChopperSettings getChopperSettings() {
		return chopper;
	}

	@Override
	public MountedSettings getMountedSettings() {
		return mounted;
	}

	@Override
	public PoliceCarSettings getPoliceCarSettings() {
		return policeCars;
	}

	/** 0.23.0 Cops.K9. Values are read raw: the K9Settings record clamps them (a bad value never falls to the default). */
	private K9Settings parseK9Settings(@Nullable NodeReader cops, ConfigReport report) {
		K9Settings defaults = K9Settings.DEFAULT;
		MappingNode section = sectionOf(cops, "K9");
		if (section == null) return defaults;
		NodeReader k9Reader = NodeReader.of(section, report);
		return new K9Settings(k9Reader.get("Enabled").asBool().orDefault(defaults.enabled()),
		                      k9Reader.get("Min_Level").asInt().orDefault(defaults.minLevel()),
		                      k9Reader.get("Health").asDouble().orDefault(defaults.health()),
		                      k9Reader.get("Speed").asDouble().orDefault(defaults.speed()),
		                      k9Reader.get("Bite_Damage").asDouble().orDefault(defaults.biteDamage()),
		                      k9Reader.get("Attack_Range").asDouble().orDefault(defaults.attackRange()),
		                      k9Reader.get("Bark_Radius").asDouble().orDefault(defaults.barkRadius()),
		                      k9Reader.get("Scent_Seconds").asInt().orDefault(defaults.scentSeconds()),
		                      k9Reader.get("Check_Interval_Seconds").asInt().orDefault(defaults.checkIntervalSeconds()),
		                      k9Reader.get("Return_Seconds").asInt().orDefault(defaults.returnSeconds()),
		                      k9Reader.get("Overdue_Seconds").asInt().orDefault(defaults.overdueSeconds()),
		                      k9Reader.get("Answer_Radius").asDouble().orDefault(defaults.answerRadius()));
	}

	/**
	 * 0.23.0 Cops.Chopper. {@code Health} (0.24.0) replaces {@code Hit_Points}: an old {@code Hit_Points} is not read and
	 * gives one warning that names both keys. An absent {@code Parts} list is the three DEFAULT parts; a present one is
	 * parsed and any part outside the helicopter box is dropped with one warning. If nothing survives (empty list or all dropped), the DEFAULT
	 * parts are used so the chopper is never invisible. {@code Types}, {@code Type} and {@code Second_Type} (0.24.0) name
	 * what each helicopter is.
	 */
	private ChopperSettings parseChopperSettings(@Nullable NodeReader cops, ConfigReport report) {
		ChopperSettings defaults = ChopperSettings.DEFAULT;
		MappingNode     section  = sectionOf(cops, "Chopper");
		if (section == null) return defaults;
		NodeReader chopperReader = NodeReader.of(section, report);
		List<MappingNode> partSections = chopperReader.get("Parts").asList().ofMappings().orNull();
		List<ChopperSettings.Part> parsed = partSections == null ? List.of() : parseChopperParts(partSections, report);
		List<ChopperSettings.Part> parts  = parsed.isEmpty() ? defaults.parts() : parsed;
		if (chopperReader.has("Hit_Points")) {
			report.add(Severity.WARNING, locationOf(chopperReader.get("Hit_Points"), chopperReader), "Cops.Chopper.Hit_Points",
			           "a count of hits, replaced in 0.24.0 by Cops.Chopper.Health (in weapon damage) and ignored; "
			           + "set Health instead", "config.note");
		}
		// DECISIONS-DEFAULTED: Bark_Radius floor 0.5 lives in K9Settings, not here; negative Second_Min_Level
		// becomes 0 in the ChopperSettings record; empty or all-dropped Parts fall back to ChopperSettings.DEFAULT.
		ChopperSettings plain = new ChopperSettings(chopperReader.get("Enabled").asBool().orDefault(defaults.enabled()),
		                           chopperReader.get("Min_Level").asInt().orDefault(defaults.minLevel()),
		                           chopperReader.get("Second_Min_Level").asInt().orDefault(defaults.secondMinLevel()),
		                           chopperReader.get("Above").asDouble().orDefault(defaults.above()),
		                           chopperReader.get("Orbit_Radius").asDouble().orDefault(defaults.orbitRadius()),
		                           chopperReader.get("Orbit_Seconds").asDouble().orDefault(defaults.orbitSeconds()),
		                           chopperReader.get("Spawn_Distance").asDouble().orDefault(defaults.spawnDistance()),
		                           chopperReader.get("Beam_Radius").asDouble().orDefault(defaults.beamRadius()),
		                           chopperReader.get("Health").asDouble().orDefault(defaults.health()),
		                           chopperReader.get("Gun_Range").asDouble().orDefault(defaults.gunRange()),
		                           chopperReader.get("Search_Time_Bought").asInt().orDefault(defaults.searchTimeBought()),
		                           chopperReader.get("Crash_Seconds").asInt().orDefault(defaults.crashSeconds()),
		                           parts, chopperReader.get("Model").asString().orNull());

		Map<String, ChopperSettings.Type> types   = parseChopperTypes(sectionOf(chopperReader, "Types"), plain.type(1), report);
		Set<String>                       unknown = new HashSet<>();
		ChopperSettings.Type              first   = chopperType(chopperReader, "Type", types, unknown, report);
		ChopperSettings.Type              second  = chopperType(chopperReader, "Second_Type", types, unknown, report);
		return new ChopperSettings(plain.enabled(), plain.minLevel(), plain.secondMinLevel(), plain.above(),
		                           plain.orbitRadius(), plain.orbitSeconds(), plain.spawnDistance(), plain.beamRadius(),
		                           plain.health(), plain.gunRange(), plain.searchTimeBought(), plain.crashSeconds(),
		                           plain.parts(), plain.model(), first, second);
	}

	/** {@code Cops.Chopper.Types}: a key left out of a type takes {@code plain}'s value. */
	private static Map<String, ChopperSettings.Type> parseChopperTypes(@Nullable MappingNode section,
	                                                                   ChopperSettings.Type plain, ConfigReport report) {
		Map<String, ChopperSettings.Type> types = new HashMap<>();
		if (section == null) return types;
		NodeReader reader = NodeReader.of(section, report);
		for (String id : reader.keys()) {
			MappingNode node = reader.get(id).asMapping().required().orNull();
			if (node == null) continue;
			NodeReader type  = NodeReader.of(node, report);
			String     model = type.get("Model").asString().orNull();
			types.put(id, new ChopperSettings.Type(id, model == null ? plain.model() : model,
			                                       type.get("Health").asDouble().orDefault(plain.health()),
			                                       type.get("Callsign").asString().orDefault(plain.callsign()),
			                                       type.get("Speed").asDouble().orDefault(plain.speed()),
			                                       type.get("Above").asDouble().orDefault(plain.above()),
			                                       type.get("Orbit_Radius").asDouble().orDefault(plain.orbitRadius()),
			                                       type.get("Orbit_Seconds").asDouble().orDefault(plain.orbitSeconds()),
			                                       type.get("Beam_Radius").asDouble().orDefault(plain.beamRadius())));
		}
		return types;
	}

	/** The type {@code key} names; null (the plain values) when it names none or an unknown one, one warning per id. */
	private static @Nullable ChopperSettings.Type chopperType(NodeReader chopper, String key,
	                                                          Map<String, ChopperSettings.Type> types, Set<String> unknown,
	                                                          ConfigReport report) {
		String id = chopper.get(key).asString().orNull();
		if (id == null || id.isBlank()) return null;
		ChopperSettings.Type type = types.get(id);
		if (type == null && unknown.add(id)) {
			report.add(Severity.WARNING, locationOf(chopper.get(key), chopper), "Cops.Chopper." + key,
			           "unknown helicopter type '" + id + "' (an id from Cops.Chopper.Types); the values directly under "
			           + "Cops.Chopper are used", "config.unknown_type");
		}
		return type;
	}

	private static List<ChopperSettings.Part> parseChopperParts(List<MappingNode> sections, ConfigReport report) {
		List<ChopperSettings.Part> parts = new ArrayList<>();
		for (MappingNode section : sections) {
			NodeReader part = NodeReader.of(section, report);
			String     material        = part.get("Material").asString().orDefault("GRAY_CONCRETE");
			int        customModelData = part.get("Custom_Model_Data").asInt().orDefault(0);
			double     right           = part.get("Right").asDouble().orDefault(0.0);
			double     up              = part.get("Up").asDouble().orDefault(0.0);
			double     forward         = part.get("Forward").asDouble().orDefault(0.0);
			boolean    small           = part.get("Small").asBool().orDefault(false);
			if (Double.isNaN(right) || Double.isNaN(up) || Double.isNaN(forward)
			    || Math.abs(right) > 1.5 || Math.abs(forward) > 1.5 || Math.abs(up) > 1.0) {
				report.add(Severity.WARNING, section.location(), "Cops.Chopper.Parts",
				           "part " + material + " at Right " + right + " Up " + up + " Forward " + forward
				           + " is outside the chopper box (1.5 wide, 1.0 high), dropped", "config.range");
				continue;
			}
			parts.add(new ChopperSettings.Part(material, customModelData, right, up, forward, small));
		}
		return parts;
	}

	private MountedSettings parseMountedSettings(@Nullable NodeReader cops, ConfigReport report) {
		MountedSettings defaults = MountedSettings.DEFAULT;
		MappingNode     section  = sectionOf(cops, "Mounted");
		if (section == null) return defaults;
		NodeReader mountedReader = NodeReader.of(section, report);
		return new MountedSettings(mountedReader.get("Enabled").asBool().orDefault(defaults.enabled()),
		                           mountedReader.get("Min_Level").asInt().orDefault(defaults.minLevel()),
		                           mountedReader.get("Speed").asDouble().orDefault(defaults.speed()),
		                           mountedReader.get("Knock_Off_Chance").asDouble().orDefault(defaults.knockOffChance()),
		                           mountedReader.get("Free_Horse_Seconds").asInt()
		                               .orDefault(defaults.freeHorseSeconds()),
		                           mountedReader.get("Remount_Radius").asDouble().orDefault(defaults.remountRadius()));
	}

	private PoliceCarSettings parsePoliceCarSettings(@Nullable NodeReader cops, ConfigReport report) {
		PoliceCarSettings defaults = PoliceCarSettings.DEFAULT;
		MappingNode       section  = sectionOf(cops, "Police_Cars");
		if (section == null) return defaults;
		NodeReader policeReader = NodeReader.of(section, report);
		return new PoliceCarSettings(policeReader.get("Enabled").asBool().orDefault(defaults.enabled()),
		                             policeReader.get("Min_Level").asInt().orDefault(defaults.minLevel()),
		                             policeReader.get("Car_Type").asString().orDefault(defaults.carType()),
		                             policeReader.get("Max_Per_Chase").asInt().orDefault(defaults.maxPerChase()),
		                             policeReader.get("Bail_Distance").asDouble().orDefault(defaults.bailDistance()),
		                             policeReader.get("Remount_Radius").asDouble().orDefault(defaults.remountRadius()),
		                             policeReader.get("Free_Car_Seconds").asInt().orDefault(defaults.freeCarSeconds()));
	}

	private CheckInSettings parseCheckInSettings(@Nullable NodeReader cops, ConfigReport report) {
		CheckInSettings defaults = CheckInSettings.DEFAULT;
		MappingNode     section  = sectionOf(cops, "Check_In");
		if (section == null) return defaults;

		NodeReader checkIn = NodeReader.of(section, report);
		return new CheckInSettings(checkIn.get("Enable").asBool().orDefault(defaults.enabled()),
		                           checkIn.get("Check_In_Seconds").asInt().min(1).orDefault(defaults.checkInSeconds()),
		                           checkIn.get("Silent_Seconds").asInt().min(1).orDefault(defaults.silentSeconds()),
		                           checkIn.get("Scene_Radius").asDouble().min(0.0).orDefault(defaults.sceneRadius()),
		                           checkIn.get("Scene_Seconds").asInt().min(0).orDefault(defaults.sceneSeconds()),
		                           checkIn.get("Spawn_Grace_Seconds").asInt().min(0)
		                                  .orDefault(defaults.spawnGraceSeconds()),
		                           checkIn.get("Pursuit_Presumed").asBool().orDefault(defaults.pursuitPresumed()),
		                           checkIn.get("Show_Timer").asBool().orDefault(defaults.showTimer()));
	}

	private RegroupSettings parseRegroupSettings(@Nullable NodeReader cops, ConfigReport report) {
		RegroupSettings defaults = RegroupSettings.DEFAULT;
		MappingNode     section  = sectionOf(cops, "Regroup");
		if (section == null) return defaults;

		NodeReader regroup = NodeReader.of(section, report);
		boolean    enabled = regroup.get("Enabled").asBool().orDefault(defaults.enabled());
		int        casualties = regroup.get("Casualties").asInt().min(1).orDefault(defaults.casualties());
		int windowSeconds = regroup.get("Window_Seconds").asInt().min(0).orDefault((int) (defaults.windowMs() / 1000L));
		int fallBackSeconds = regroup.get("Fall_Back_Seconds").asInt().min(0)
				.orDefault((int) (defaults.fallBackMs() / 1000L));
		int cooldownSeconds = regroup.get("Cooldown_Seconds").asInt().min(0)
				.orDefault((int) (defaults.cooldownMs() / 1000L));
		double arrival = regroup.get("Arrival_Radius").asDouble().min(0.0).orDefault(defaults.arrivalRadius());

		return new RegroupSettings(enabled, casualties, windowSeconds * 1000L, fallBackSeconds * 1000L,
		                           cooldownSeconds * 1000L, arrival);
	}

	private DispatchSettings parseDispatchSettings(@Nullable NodeReader cops, ConfigReport report) {
		DispatchSettings defaults = DispatchSettings.DEFAULT;
		MappingNode      section  = sectionOf(cops, "Dispatch");
		if (section == null) return defaults;

		NodeReader dispatch = NodeReader.of(section, report);
		int        minEta   = dispatch.get("Min_Eta_Seconds").asInt().min(0).orDefault(defaults.minEtaSeconds());
		int        maxEta   = dispatch.get("Max_Eta_Seconds").asInt().min(0).orDefault(defaults.maxEtaSeconds());
		return new DispatchSettings(dispatch.get("Enabled").asBool().orDefault(defaults.enabled()),
		                            dispatch.get("Unit_Speed").asDouble().min(0.1).orDefault(defaults.unitSpeed()),
		                            Math.min(minEta, maxEta), maxEta,
		                            dispatch.get("Station_Radius").asDouble().min(0.0).orDefault(defaults.stationRadius()),
		                            dispatch.get("Rejoin_Grace_Seconds").asInt().min(0)
		                                    .orDefault(defaults.rejoinGraceSeconds()));
	}

	private BreatherSettings parseBreatherSettings(@Nullable NodeReader cops, ConfigReport report) {
		BreatherSettings defaults = BreatherSettings.DEFAULT;
		MappingNode      section  = sectionOf(cops, "Breather");
		if (section == null) return defaults;

		NodeReader    breather = NodeReader.of(section, report);
		List<Integer> seconds  = breatherSeconds(breather, report);
		return new BreatherSettings(breather.get("Enabled").asBool().orDefault(defaults.enabled()),
		                            seconds == null || seconds.isEmpty() ? defaults.seconds() : seconds,
		                            breather.get("Wipe_Window_Seconds").asInt().min(0)
		                                    .orDefault(defaults.wipeWindowSeconds()));
	}

	/** {@code Seconds}: a list of whole numbers; a non-number entry is reported and the whole list falls back. */
	private static @Nullable List<Integer> breatherSeconds(NodeReader breather, ConfigReport report) {
		NodeReader.NodeAccess access = breather.get("Seconds");
		List<String>          raw    = access.asList().ofStrings().orNull();
		if (raw == null) return null;

		List<Integer> parsed = new ArrayList<>();
		for (String entry : raw) {
			try {
				parsed.add(Math.max(0, Integer.parseInt(entry.trim())));
			} catch (NumberFormatException e) {
				report.add(Severity.WARNING, breather.mapping().location(), "Breather.Seconds",
				           "'" + entry + "' is not a number, the default breathers are used", "config.type");
				return null;
			}
		}
		return parsed;
	}

	private HandoffSettings parseHandoffSettings(@Nullable NodeReader cops, ConfigReport report) {
		HandoffSettings defaults = HandoffSettings.DEFAULT;
		MappingNode     section  = sectionOf(cops, "Handoff");
		if (section == null) return defaults;

		NodeReader handoff = NodeReader.of(section, report);
		return new HandoffSettings(handoff.get("Enabled").asBool().orDefault(defaults.enabled()),
		                           handoff.get("Heading_Seconds").asInt().min(1).orDefault(defaults.headingSeconds()),
		                           handoff.get("Bias_Seconds").asInt().min(0).orDefault(defaults.biasSeconds()),
		                           handoff.get("Cone_Degrees").asDouble().min(1.0).orDefault(defaults.coneDegrees()),
		                           // 0.21.1: Math.max, as the 0.21.0 clamps: a negative lead is no lead, not the default 24
		                           Math.max(0.0, handoff.get("Lead_Blocks").asDouble().orDefault(defaults.leadBlocks())),
		                           // 0.21.1 r6 (T-423): optional, clamped into 0..1 like Lead_Blocks (no revert to the default)
		                           Math.min(1.0, Math.max(0.0, handoff.get("Spawn_Between").asDouble()
		                                                              .orDefault(defaults.spawnBetween()))));
	}

	/**
	 * {@code Cops.Return.Watched_Cap_Seconds} (0.21.1 r6), optional, read here rather than through {@link CopSettings}
	 * (a new key never lived in settings.yml, so it needs no MovedSetting fallback). Its siblings {@code Max_Ticks} and
	 * {@code Station_Arrival_Distance} are read by {@link CopSettings}, so they are touched here to stay known keys.
	 */
	private static int parseReturnWatchedCap(@Nullable NodeReader cops, ConfigReport report) {
		MappingNode section = sectionOf(cops, "Return");
		if (section == null) return DEFAULT_RETURN_WATCHED_CAP_SECONDS;
		NodeReader ret = NodeReader.of(section, report);
		ret.markAllKeysTouched();
		return ret.get("Watched_Cap_Seconds").asInt().orDefault(DEFAULT_RETURN_WATCHED_CAP_SECONDS);
	}

	// 0.21.0: clamped with Math.max (not NodeReader.min) so a too-small value clamps up rather than reverting to the default
	private StandoffSettings parseStandoffSettings(@Nullable NodeReader cops, ConfigReport report) {
		StandoffSettings defaults = StandoffSettings.DEFAULT;
		MappingNode      section  = sectionOf(cops, "Standoff");
		if (section == null) return defaults;

		NodeReader standoff = NodeReader.of(section, report);
		return new StandoffSettings(standoff.get("Enabled").asBool().orDefault(defaults.enabled()),
		                            Math.max(1, standoff.get("Timer_Seconds").asInt().orDefault(defaults.timerSeconds())),
		                            Math.max(1, standoff.get("Negotiate_Seconds").asInt().orDefault(defaults.negotiateSeconds())),
		                            Math.max(1, standoff.get("Unreachable_Seconds").asInt().orDefault(defaults.unreachableSeconds())),
		                            Math.max(1, standoff.get("Man_Down_Count").asInt().orDefault(defaults.manDownCount())),
		                            Math.max(1, standoff.get("Man_Down_Window_Seconds").asInt().orDefault(defaults.manDownWindowSeconds())),
		                            Math.max(1.0, standoff.get("Spot_Radius").asDouble().orDefault(defaults.spotRadius())),
		                            Math.max(1, standoff.get("Post_Count").asInt().orDefault(defaults.postCount())),
		                            Math.max(2.0, standoff.get("Post_Radius").asDouble().orDefault(defaults.postRadius())),
		                            Math.max(0, standoff.get("Stars_On_Timeout").asInt().orDefault(defaults.starsOnTimeout())),
		                            Math.max(0, standoff.get("Cooldown_Seconds").asInt().orDefault(defaults.cooldownSeconds())));
	}

	// 0.21.0: clamped with Math.max, see parseStandoffSettings
	private BreachSettings parseBreachSettings(@Nullable NodeReader cops, ConfigReport report) {
		BreachSettings defaults = BreachSettings.DEFAULT;
		MappingNode    section  = sectionOf(cops, "Breach");
		if (section == null) return defaults;

		NodeReader breach = NodeReader.of(section, report);
		MappingNode flashSection = breach.get("Flashbang").asMapping().orNull();
		NodeReader  flash        = flashSection == null ? null : NodeReader.of(flashSection, report);
		int    flashMinStars = flash == null ? defaults.flashbangMinStars() : Math.max(1,
		                                                                              flash.get("Min_Stars").asInt().orDefault(defaults.flashbangMinStars()));
		double flashRadius   = flash == null ? defaults.flashbangRadius() : Math.max(1.0,
		                                                                            flash.get("Radius").asDouble().orDefault(defaults.flashbangRadius()));
		int    flashTicks    = flash == null ? defaults.flashbangTicks() : Math.max(1,
		                                                                            flash.get("Ticks").asInt().orDefault(defaults.flashbangTicks()));
		return new BreachSettings(breach.get("Enabled").asBool().orDefault(defaults.enabled()),
		                          Math.max(0, breach.get("Roof_Blocks").asInt().orDefault(defaults.roofBlocks())),
		                          Math.max(1, breach.get("Door_Radius").asInt().orDefault(defaults.doorRadius())),
		                          Math.max(1, breach.get("Stack_Size").asInt().orDefault(defaults.stackSize())),
		                          Math.max(0, breach.get("Stack_Wait_Seconds").asInt().orDefault(defaults.stackWaitSeconds())),
		                          Math.max(1, breach.get("Entry_Gap_Ticks").asInt().orDefault(defaults.entryGapTicks())),
		                          Math.max(0, breach.get("Cooldown_Seconds").asInt().orDefault(defaults.cooldownSeconds())),
		                          flashMinStars, flashRadius, flashTicks);
	}

	private PerimeterSettings parsePerimeterSettings(@Nullable NodeReader cops, ConfigReport report) {
		PerimeterSettings defaults = PerimeterSettings.DEFAULT;
		MappingNode       section  = sectionOf(cops, "Perimeter");
		if (section == null) return defaults;

		NodeReader   perimeter = NodeReader.of(section, report);
		List<String> roles     = perimeter.get("Roles").asList().ofStrings().orNull();
		return new PerimeterSettings(perimeter.get("Enabled").asBool().orDefault(defaults.enabled()),
		                             perimeter.get("Min_Level").asInt().min(1).orDefault(defaults.minLevel()),
		                             perimeter.get("Posts").asInt().min(0).orDefault(defaults.posts()),
		                             roles != null ? roles.stream().map(String::trim).toList() : defaults.roles(),
		                             perimeter.get("Max_Seconds").asInt().min(0).orDefault(defaults.maxSeconds()),
		                             perimeter.get("Lane_Length").asDouble().min(0.0).orDefault(defaults.laneLength()),
		                             perimeter.get("Sight_Range").asDouble().min(1.0).orDefault(defaults.sightRange()),
		                             perimeter.get("Leash_Radius").asDouble().min(0.0).orDefault(defaults.leashRadius()));
	}

	private PatrolSettings parsePatrolSettings(@Nullable NodeReader cops, ConfigReport report) {
		PatrolSettings defaults = PatrolSettings.DEFAULT;
		MappingNode    section  = sectionOf(cops, "Patrol");
		if (section == null) return defaults;

		NodeReader patrol = NodeReader.of(section, report);
		int        pauseMin = patrol.get("Pause_Seconds_Min").asInt().min(0).orDefault(defaults.pauseSecondsMin());
		int        pauseMax = patrol.get("Pause_Seconds_Max").asInt().min(0).orDefault(defaults.pauseSecondsMax());
		if (pauseMin > pauseMax) {
			report.add(Severity.WARNING, patrol.mapping().location(), "Patrol.Pause_Seconds_Min",
			           "Pause_Seconds_Min " + pauseMin + " is above Pause_Seconds_Max " + pauseMax
			           + ", the pause keeps its default range", "config.range");
			pauseMin = defaults.pauseSecondsMin();
			pauseMax = defaults.pauseSecondsMax();
		}
		return new PatrolSettings(patrol.get("Enable").asBool().orDefault(defaults.enabled()),
		                          patrol.get("Cops_Per_Station").asInt().min(0).orDefault(defaults.copsPerStation()),
		                          patrol.get("Activation_Radius").asInt().min(1).orDefault(defaults.activationRadius()),
		                          patrol.get("Despawn_Radius").asInt().min(1).orDefault(defaults.despawnRadius()),
		                          patrol.get("Despawn_After_Seconds").asInt().min(0)
		                                .orDefault(defaults.despawnAfterSeconds()),
		                          patrol.get("Beat_Radius").asInt().min(1).orDefault(defaults.beatRadius()),
		                          pauseMin, pauseMax,
		                          patrol.get("Tier").asInt().min(1).orDefault(defaults.tier()),
		                          patrol.get("Report_Wanted").asBool().orDefault(defaults.reportWanted()),
		                          patrol.get("Respawn_Seconds").asInt().min(0).orDefault(defaults.respawnSeconds()));
	}

	private WarningSettings parseWarningSettings(@Nullable NodeReader cops, ConfigReport report) {
		WarningSettings defaults = WarningSettings.DEFAULT;
		MappingNode     section  = sectionOf(cops, "Warning");
		if (section == null) return defaults;

		NodeReader warning = NodeReader.of(section, report);
		return new WarningSettings(warning.get("Enable").asBool().orDefault(defaults.enabled()),
		                           warning.get("Range").asDouble().min(0.0).orDefault(defaults.range()),
		                           warning.get("Seconds").asInt().min(0).orDefault(defaults.seconds()),
		                           warning.get("Repeat_Seconds").asInt().min(0).orDefault(defaults.repeatSeconds()));
	}

	private PullOverSettings parsePullOverSettings(@Nullable NodeReader cops, ConfigReport report) {
		PullOverSettings defaults = PullOverSettings.DEFAULT;
		MappingNode      section  = sectionOf(cops, "Pull_Over");
		if (section == null) return defaults;

		NodeReader pullOver = NodeReader.of(section, report);
		return new PullOverSettings(pullOver.get("Enable").asBool().orDefault(defaults.enabled()),
		                            pullOver.get("Range").asDouble().min(1.0).orDefault(defaults.range()),
		                            pullOver.get("Speed_Limit").asDouble().min(1.0).orDefault(defaults.speedLimit()),
		                            pullOver.get("Comply_Seconds").asInt().min(1).orDefault(defaults.complySeconds()),
		                            pullOver.get("Stop_Speed").asDouble().min(0.0).orDefault(defaults.stopSpeed()),
		                            pullOver.get("Stop_Hold_Seconds").asInt().min(0)
		                                    .orDefault(defaults.stopHoldSeconds()),
		                            pullOver.get("Ticket_Amount").asDouble().min(0.0).orDefault(defaults.ticketAmount()),
		                            pullOver.get("Repeat_Seconds").asInt().min(0).orDefault(defaults.repeatSeconds()));
	}

	private TrackerSettings parseTrackerSettings(@Nullable NodeReader cops, ConfigReport report) {
		TrackerSettings defaults = TrackerSettings.DEFAULT;
		MappingNode     section  = sectionOf(cops, "Tracker");
		if (section == null) return defaults;

		NodeReader tracker = NodeReader.of(section, report);
		return new TrackerSettings(tracker.get("Enable").asBool().orDefault(defaults.enabled()),
		                           tracker.get("Min_Level").asInt().min(1).orDefault(defaults.minLevel()),
		                           tracker.get("Tag_Seconds").asInt().min(0).orDefault(defaults.tagSeconds()),
		                           tracker.get("Tag_Range").asDouble().min(0.0).orDefault(defaults.tagRange()),
		                           tracker.get("Ping_Seconds").asInt().min(0).orDefault(defaults.pingSeconds()),
		                           tracker.get("Expire_Seconds").asInt().min(0).orDefault(defaults.expireSeconds()));
	}

	private SirenSettings parseSirenSettings(@Nullable NodeReader cops, ConfigReport report) {
		SirenSettings defaults = SirenSettings.DEFAULT;
		MappingNode   section  = sectionOf(cops, "Siren");
		if (section == null) return defaults;

		NodeReader siren = NodeReader.of(section, report);
		return new SirenSettings(siren.get("Enable").asBool().orDefault(defaults.enabled()),
		                         siren.get("Interval_Seconds").asInt().min(1).orDefault(defaults.intervalSeconds()),
		                         siren.get("Min_Distance").asDouble().min(0.0).orDefault(defaults.minDistance()),
		                         siren.get("Sound").asString().orDefault(defaults.sound()),
		                         (float) siren.get("Volume").asDouble().min(0.0).orDefault(defaults.volume()),
		                         (float) siren.get("Pitch").asDouble().min(0.5).orDefault(defaults.pitch()));
	}

	private ScannerSettings parseScannerSettings(@Nullable NodeReader cops, ConfigReport report) {
		ScannerSettings defaults = ScannerSettings.DEFAULT;
		MappingNode     section  = sectionOf(cops, "Scanner");
		if (section == null) return defaults;

		NodeReader scanner = NodeReader.of(section, report);
		MappingNode itemSection = scanner.get("Item").asMapping().orNull();
		NodeReader  item        = itemSection == null ? null : NodeReader.of(itemSection, report);
		List<String> lore = item == null ? null : item.get("Lore").asList().ofStrings().orNull();
		return new ScannerSettings(scanner.get("Enable").asBool().orDefault(defaults.enabled()),
		                           scanner.get("Range").asDouble().min(0.0).orDefault(defaults.range()),
		                           item == null ? defaults.itemMaterial()
		                                        : item.get("Material").asString().orDefault(defaults.itemMaterial()),
		                           item == null ? defaults.itemName()
		                                        : item.get("Name").asString().orDefault(defaults.itemName()),
		                           lore != null ? lore : defaults.itemLore());
	}

	private SightSettings parseSightSettings(@Nullable NodeReader cops, ConfigReport report) {
		SightSettings defaults = SightSettings.DEFAULT;
		MappingNode   section  = sectionOf(cops, "Sight");
		if (section == null) return defaults;

		NodeReader sight = NodeReader.of(section, report);
		return new SightSettings(sight.get("Enable").asBool().orDefault(defaults.enabled()),
		                         sight.get("Dark_Max_Level").asInt().min(0).orDefault(defaults.darkMaxLevel()),
		                         sight.get("Dark_Factor").asDouble().min(0.0).max(1.0).orDefault(defaults.darkFactor()),
		                         sight.get("Dim_Max_Level").asInt().min(0).orDefault(defaults.dimMaxLevel()),
		                         sight.get("Dim_Factor").asDouble().min(0.0).max(1.0).orDefault(defaults.dimFactor()),
		                         sight.get("Crowd_Factor").asDouble().min(0.0).max(1.0).orDefault(defaults.crowdFactor()),
		                         sight.get("Crowd_Min_Civilians").asInt().min(0)
		                              .orDefault(defaults.crowdMinCivilians()),
		                         sight.get("Crowd_Radius").asDouble().min(0.0).orDefault(defaults.crowdRadius()),
		                         sight.get("Crowd_Out_Of_Contact_Seconds").asInt().min(0)
		                              .orDefault(defaults.crowdOutOfContactSeconds()),
		                         sight.get("Sneak_Factor").asDouble().min(0.0).max(1.0).orDefault(defaults.sneakFactor()),
		                         sight.get("Min_Factor").asDouble().min(0.0).max(1.0).orDefault(defaults.minFactor()),
		                         sight.get("Shot_Reset_Seconds").asInt().min(0).orDefault(defaults.shotResetSeconds()));
	}

	private OverwatchSettings parseOverwatchSettings(@Nullable NodeReader cops, ConfigReport report) {
		OverwatchSettings defaults = OverwatchSettings.DEFAULT;
		MappingNode       section  = sectionOf(cops, "Overwatch");
		if (section == null) return defaults;

		NodeReader overwatch = NodeReader.of(section, report);
		double     ringMin   = overwatch.get("Ring_Min").asDouble().min(0.0).orDefault(defaults.ringMin());
		double     ringMax   = overwatch.get("Ring_Max").asDouble().min(0.0).orDefault(defaults.ringMax());
		if (ringMin > ringMax) {
			report.add(Severity.WARNING, overwatch.mapping().location(), "Overwatch.Ring_Min",
			           "Ring_Min " + ringMin + " is above Ring_Max " + ringMax + ", the ring keeps its default range",
			           "config.range");
			ringMin = defaults.ringMin();
			ringMax = defaults.ringMax();
		}
		return new OverwatchSettings(overwatch.get("Enable").asBool().orDefault(defaults.enabled()),
		                             overwatch.get("Min_Level").asInt().min(1).orDefault(defaults.minLevel()),
		                             overwatch.get("Role").asString().orDefault(defaults.role()),
		                             ringMin, ringMax,
		                             overwatch.get("Columns").asInt().min(1).orDefault(defaults.columns()),
		                             overwatch.get("Min_Height").asInt().min(0).orDefault(defaults.minHeight()),
		                             overwatch.get("Sight_Range").asDouble().min(0.0).orDefault(defaults.sightRange()),
		                             overwatch.get("Max_Failures").asInt().min(1).orDefault(defaults.maxFailures()),
		                             overwatch.get("Reach_Seconds").asInt().min(0).orDefault(defaults.reachSeconds()),
		                             overwatch.get("Max_Seconds").asInt().min(0).orDefault(defaults.maxSeconds()));
	}

	private ScannerMapSettings parseScannerMapSettings(@Nullable NodeReader cops, ConfigReport report) {
		ScannerMapSettings defaults = ScannerMapSettings.DEFAULT;
		MappingNode        section  = sectionOf(cops, "Scanner_Map");
		if (section == null) return defaults;

		NodeReader scannerMap   = NodeReader.of(section, report);
		MappingNode itemSection = scannerMap.get("Item").asMapping().orNull();
		NodeReader  item        = itemSection == null ? null : NodeReader.of(itemSection, report);
		List<String> lore = item == null ? null : item.get("Lore").asList().ofStrings().orNull();
		return new ScannerMapSettings(scannerMap.get("Enable").asBool().orDefault(defaults.enabled()),
		                              scannerMap.get("Blocks_Per_Pixel").asInt().min(1)
		                                        .orDefault(defaults.blocksPerPixel()),
		                              scannerMap.get("Refresh_Ticks").asInt().min(1).orDefault(defaults.refreshTicks()),
		                              scannerMap.get("Show_Hideouts").asBool().orDefault(defaults.showHideouts()),
		                              item == null ? defaults.itemName()
		                                           : item.get("Name").asString().orDefault(defaults.itemName()),
		                              lore != null ? lore : defaults.itemLore());
	}

	private DisguiseSettings parseDisguiseSettings(@Nullable NodeReader cops, ConfigReport report) {
		DisguiseSettings defaults = DisguiseSettings.DEFAULT;
		MappingNode      section  = sectionOf(cops, "Disguise");
		if (section == null) return defaults;

		NodeReader disguise = NodeReader.of(section, report);
		List<String> maskItems     = disguise.get("Mask_Items").asList().ofStrings().orNull();
		List<String> maskWearables = disguise.get("Mask_Wearables").asList().ofStrings().orNull();
		List<String> policeOutfit  = disguise.get("Police_Outfit").asList().ofStrings().orNull();
		if (disguise.has("Match_Needed")) {
			report.add(Severity.WARNING, locationOf(disguise.get("Match_Needed"), disguise), "Cops.Disguise.Match_Needed",
			           "replaced by Changes_Needed in 0.21.5 and ignored", "config.note");
		}
		return new DisguiseSettings(disguise.get("Enable").asBool().orDefault(defaults.enabled()),
		                            maskItems != null ? maskItems : defaults.maskItems(),
		                            maskWearables != null ? maskWearables : defaults.maskWearables(),
		                            policeOutfit != null ? policeOutfit : defaults.policeOutfit(),
		                            disguise.get("Outfit_Max_Level").asInt().min(0).orDefault(defaults.outfitMaxLevel()),
		                            disguise.get("Changes_Needed").asInt().min(1).orDefault(defaults.changesNeeded()),
		                            parseByDifficulty(disguise, report));
	}

	/** {@code Cops.Disguise.By_Difficulty}: a row or a field left out keeps the shipped scale. */
	private Map<NpcDifficulty, DisguiseSettings.Recognition> parseByDifficulty(NodeReader disguise, ConfigReport report) {
		MappingNode section = disguise.get("By_Difficulty").asMapping().orNull();
		if (section == null) return DisguiseSettings.DEFAULT_BY_DIFFICULTY;

		NodeReader rows = NodeReader.of(section, report);
		Map<NpcDifficulty, DisguiseSettings.Recognition> result = new EnumMap<>(NpcDifficulty.class);
		for (NpcDifficulty difficulty : NpcDifficulty.values()) {
			DisguiseSettings.Recognition base = DisguiseSettings.DEFAULT_BY_DIFFICULTY.get(difficulty);
			String key = difficulty.name().charAt(0) + difficulty.name().substring(1).toLowerCase(Locale.ROOT);
			MappingNode node = rows.get(key).asMapping().orNull();
			if (node == null) {
				result.put(difficulty, base);
				continue;
			}

			NodeReader row = NodeReader.of(node, report);
			result.put(difficulty, new DisguiseSettings.Recognition(
					row.get("Extra_Changes").asInt().min(0).orDefault(base.extraChanges()),
					row.get("Memory_Seconds").asDouble().min(1).orDefault(base.memorySeconds())));
		}
		return result;
	}

	private boolean parseLookoutEnabled(@Nullable NodeReader cops, ConfigReport report) {
		MappingNode section = sectionOf(cops, "Lookout");
		if (section == null) return true;

		return NodeReader.of(section, report).get("Enable").asBool().orDefault(true);
	}

	private ShotNoiseSettings parseShotNoiseSettings(@Nullable NodeReader cops, ConfigReport report) {
		ShotNoiseSettings defaults = ShotNoiseSettings.DEFAULT;
		MappingNode       section  = sectionOf(cops, "Shot_Noise");
		if (section == null) return defaults;

		NodeReader noise   = NodeReader.of(section, report);
		boolean    enabled = noise.get("Enabled").asBool().orDefault(defaults.enabled());
		MappingNode radiusSection = noise.get("Radius").asMapping().orNull();
		if (radiusSection == null) return new ShotNoiseSettings(enabled, defaults.radius());

		NodeReader          radiusReader = NodeReader.of(radiusSection, report);
		Map<String, Double> radius       = new HashMap<>();
		for (String type : radiusReader.keys()) {
			radius.put(type.toUpperCase(Locale.ROOT), radiusReader.get(type).asDouble().min(0.0).orDefault(0.0));
		}
		return new ShotNoiseSettings(enabled, Map.copyOf(radius));
	}

	private void loadTiers(@Nullable NodeReader cops, ConfigReport report, @Nullable ItemParser itemParser) {
		if (cops == null) return;

		MappingNode tiersSection = cops.get("Tiers").asMapping().required().orNull();
		if (tiersSection == null) return;

		NodeReader tiersReader = NodeReader.of(tiersSection, report);
		boolean    hasCopsTactics = cops.get("Tactics").asMapping().orNull() != null;

		for (String key : tiersReader.keys()) {
			MappingNode tierNode = tiersReader.get(key).asMapping().required().orNull();
			if (tierNode == null) continue;

			int tierNum;
			try {
				tierNum = Integer.parseInt(key);
			} catch (NumberFormatException e) {
				log.warn("Cop tier key '{}' is not an integer — skipping", key);
				continue;
			}

			NodeReader tier = NodeReader.of(tierNode, report);

			List<String>    weaponNamePool = new ArrayList<>();
			List<ItemStack> weaponPool     = new ArrayList<>();

			for (String entry : tier.get("Weapon_Pool").asList().ofStrings().orEmpty()) {
				if (entry == null || entry.isBlank()) continue;

				if (entry.toLowerCase(Locale.ROOT).startsWith("weapon:")) {
					weaponNamePool.add(entry.substring("weapon:".length()).trim());
				} else {
					weaponNamePool.add(entry);
					ItemStack parsed = parseItem(entry, itemParser);
					if (parsed != null) weaponPool.add(parsed);
				}
			}

			String difficultyStr = tier.get("Difficulty").asString().orNull();

			MappingNode wearSection = tier.get("Wearables").asMapping().orNull();
			NodeReader  wear        = wearSection != null ? NodeReader.of(wearSection, report) : null;

			MappingNode tierTacticsSection = tier.get("Tactics").asMapping().orNull();
			NodeReader  tierTactics = tierTacticsSection != null ? NodeReader.of(tierTacticsSection, report) : null;

			CopTierConfig tierConfig = new CopTierConfig(
					tierNum,
					tier.get("Display_Name").asString().required().orDefault("&9Police"),
					tier.get("Health").asDouble().min(0).required().orDefault(20.0),
					tier.get("Damage").asDouble().min(0).required().orDefault(2.0),
					tier.get("Speed").asDouble().min(0).orDefault(1.0),
					tier.get("Cuff_Radius").asDouble().min(0).orDefault(cuffRadius),
					tier.get("Can_Use_Weapons").asBool().orDefault(false),
					tier.get("Skip_Cuffing").asBool().orDefault(false),
					weaponNamePool, weaponPool,
					parseItem(wear == null ? null : wear.get("Helmet").asString().orNull(), itemParser),
					parseItem(wear == null ? null : wear.get("Chestplate").asString().orNull(), itemParser),
					parseItem(wear == null ? null : wear.get("Leggings").asString().orNull(), itemParser),
					parseItem(wear == null ? null : wear.get("Boots").asString().orNull(), itemParser),
					parseDifficulty(difficultyStr, "tier " + tierNum),
					TacticsConfig.read(tierTactics, report, hasCopsTactics ? tacticsDefault
							: new TacticsConfig(tacticsDefault.engagement(),
							                    TIER_ARC_DEFAULTS.getOrDefault(tierNum, tacticsDefault.formationArc()))),
					// no key: one weapon tick per AI tick, the cadence cops had before 1.13 moved guns onto server ticks
					tier.get("Fire_Rate_Multiplier").asDouble().min(0.01).orDefault(1.0 / Math.max(1, aiTickRate)),
					tier.get("Ignore_Darkness").asBool().orDefault(false));

			tiers.put(tierNum, tierConfig);
		}
	}

	private NpcDifficulty parseDifficulty(@Nullable String raw, String contextLabel) {
		if (raw == null || raw.isBlank()) return NpcDifficulty.NORMAL;
		try {
			return NpcDifficulty.valueOf(raw.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			log.warn("Unknown NPC difficulty '{}' for {} — defaulting to NORMAL.", raw, contextLabel);
			return NpcDifficulty.NORMAL;
		}
	}

	private void buildCopsPerWantedLevel(@Nullable CopSettings copSettings) {
		if (copSettings == null) {
			for (int level = 1; level <= 5; level++) {
				copsPerWantedLevel.put(level, Math.min(1 + level, maxCopsPerPlayer));
			}
			return;
		}

		for (int level = 1; level <= copSettings.getMaxWantedLevel(); level++) {
			copsPerWantedLevel.put(level, copSettings.getCountForLevel(level));
		}
	}

	@Nullable
	private ItemStack parseItem(@Nullable String entry, @Nullable ItemParser itemParser) {
		if (entry == null || entry.isBlank()) return null;

		if (itemParser != null) return itemParser.parse(entry);

		try {
			Optional<XMaterial> xMaterial = XMaterial.matchXMaterial(entry.toUpperCase(Locale.ROOT));
			if (xMaterial.isPresent()) {
				Material mat = xMaterial.get().get();
				if (mat != null) return new ItemStack(mat);
			}

			return new ItemStack(Material.STICK);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

}

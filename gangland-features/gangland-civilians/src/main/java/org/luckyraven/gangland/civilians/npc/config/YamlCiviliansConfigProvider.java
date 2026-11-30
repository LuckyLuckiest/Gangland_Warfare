package org.luckyraven.gangland.civilians.npc.config;

import com.cryptomorin.xseries.XMaterial;
import lombok.CustomLog;
import lombok.Getter;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.civilians.witness.WitnessRules;
import org.luckyraven.gangland.npc.NpcRole;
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
 * Reads {@code civilians.yml} and builds a {@link CiviliansConfig}.
 * <p>
 * Weapon-pool and wearable entries follow the same parsing convention as {@code YamlCopConfigProvider}: entries
 * prefixed with {@code weapon:} go into {@code weaponNamePool} for gangland weapon resolution; all other entries are
 * parsed via {@link ItemParser} into ItemStacks for {@code weaponPool}.
 */
@Getter
@CustomLog
public class YamlCiviliansConfigProvider {

	/** The posse type; a {@code civilians.yml} without it gets the in-code fallback (0.22.0). */
	private static final String BOUNTY_HUNTER = "bounty_hunter";

	private final CiviliansConfig config;

	/** No {@code Fire_Rate_Multiplier}: one weapon tick per AI tick, the cadence before 1.13 moved guns onto server ticks. */
	private final double defaultFireRateMultiplier;

	public YamlCiviliansConfigProvider(NodeReader reader, ConfigReport report,
	                                   boolean aiEnabled, int aiTickRate,
	                                   @Nullable ItemParser itemParser) {
		this.defaultFireRateMultiplier = 1.0 / Math.max(1, aiTickRate);

		// Sections parsed by GanglandCivilianSettings / GanglandCivilianSpawnConfigProvider (MovedSetting); touched here
		// only so the unknown-key check treats them as known.
		for (String section : List.of("Navigation", "Behaviour", "Spawn", "Spawner_Proximity")) {
			reader.get(section).asMapping().orNull();
		}

		List<String> defaultCivilian = loadDefaultEntities(reader, "Civilian");
		List<String> defaultPolice   = loadDefaultEntities(reader, "Police");

		Map<String, CivilianTypeConfig>  types  = loadTypes(reader, report, itemParser);
		Map<String, CivilianGroupConfig> groups = loadGroups(reader, report);
		RadioSettings                    shouts = loadShouts(reader, report);
		WitnessRules                     witness = WitnessRules.parse(reader);

		this.config = new CiviliansConfig(defaultCivilian, defaultPolice, types, groups, aiEnabled, aiTickRate,
		                                  shouts, witness);
	}

	// ── Loaders ───────────────────────────────────────────────────────────────

	private List<String> loadDefaultEntities(NodeReader reader, String key) {
		MappingNode defaults = reader.get("Default_Entities").asMapping().orNull();
		if (defaults == null) return new ArrayList<>();

		return NodeReader.of(defaults, reader.report()).get(key).asList().ofStrings().orEmpty();
	}

	private Map<String, CivilianTypeConfig> loadTypes(NodeReader reader, ConfigReport report,
	                                                  @Nullable ItemParser itemParser) {
		Map<String, CivilianTypeConfig> result = new LinkedHashMap<>();

		MappingNode typesSection = reader.get("Types").asMapping().orNull();
		NodeReader  types        = typesSection != null ? NodeReader.of(typesSection, report) : null;

		for (String typeId : types != null ? types.keys() : List.<String>of()) {
			MappingNode typeNode = types.get(typeId).asMapping().required().orNull();
			if (typeNode == null) continue;

			NodeReader type = NodeReader.of(typeNode, report);

			String displayName = type.get("Display_Name").asString().orDefault("&7" + typeId);
			EntityType entityType = parseEntityType(
					type.get("Entity_Type").asString().required().orDefault("VILLAGER"));
			double  health  = type.get("Health").asDouble().min(0).orDefault(20.0);
			boolean hostile = type.get("Hostile").asBool().orDefault(false);

			CivilianWearableConfig wearables = parseWearables(type, report);

			List<String> itemPool = type.get("Item_Pool").asList().ofStrings().orEmpty();

			List<String>    weaponNamePool = new ArrayList<>();
			List<ItemStack> weaponPool     = new ArrayList<>();

			for (String entry : type.get("Weapon_Pool").asList().ofStrings().orEmpty()) {
				if (entry == null || entry.isBlank()) continue;

				if (entry.toLowerCase(Locale.ROOT).startsWith("weapon:")) {
					weaponNamePool.add(entry.substring("weapon:".length()).trim());
				} else {
					weaponNamePool.add(entry);
					ItemStack parsed = parseItem(entry, itemParser);
					if (parsed != null) weaponPool.add(parsed);
				}
			}

			CivilianDropConfig drops = parseDrops(type, report);

			CivilianAIBehaviorConfig ai = parseAI(type.get("AI").asMapping().orNull(), report, typeId);

			String faction = type.get("Faction").asString().orDefault(typeId);

			result.put(typeId, new CivilianTypeConfig(typeId, displayName, entityType, health, hostile,
			                                          wearables, itemPool, weaponNamePool, weaponPool,
			                                          drops, ai, faction));
		}

		if (!result.containsKey(BOUNTY_HUNTER)) {
			log.warn("civilians.yml has no Types." + BOUNTY_HUNTER + "; using the built-in hunter type");
			result.put(BOUNTY_HUNTER, bountyHunterFallback());
		}

		return result;
	}

	/** The in-code hunter type, shaped like the shipped one: hostile, one pistol, combat on, no wander, 0 XP, no items. */
	private CivilianTypeConfig bountyHunterFallback() {
		CivilianAIBehaviorConfig ai = new CivilianAIBehaviorConfig(false, 10, false, 0, true, 4.0, 12.0, 20,
		                                                           NpcDifficulty.NORMAL, 16.0, 20,
		                                                           CivilianAIBehaviorConfig.DEFAULT_TACTICS,
		                                                           NpcMeleeProfile.DEFAULT, defaultFireRateMultiplier,
		                                                           RetreatSettings.DEFAULT, Map.of());

		return new CivilianTypeConfig(BOUNTY_HUNTER, "&c&lBounty Hunter", EntityType.PLAYER, 25.0, true,
		                              new CivilianWearableConfig("", "LEATHER_CHESTPLATE", "LEATHER_LEGGINGS", ""),
		                              List.of(), List.of("pistol"), List.of(),
		                              new CivilianDropConfig(Collections.emptyList(), 0), ai, BOUNTY_HUNTER);
	}

	private Map<String, CivilianGroupConfig> loadGroups(NodeReader reader, ConfigReport report) {
		Map<String, CivilianGroupConfig> result = new LinkedHashMap<>();

		MappingNode groupsSection = reader.get("Groups").asMapping().orNull();
		if (groupsSection == null) return result;

		NodeReader groups = NodeReader.of(groupsSection, report);

		for (String groupId : groups.keys()) {
			MappingNode groupNode = groups.get(groupId).asMapping().required().orNull();
			if (groupNode == null) continue;

			NodeReader group = NodeReader.of(groupNode, report);

			String  displayName       = group.get("Display_Name").asString().orDefault("&7" + groupId);
			boolean hostile           = group.get("Hostile").asBool().orDefault(false);
			double  healthBonus       = group.get("Health_Bonus").asDouble().orDefault(0.0);
			double  speedBonus        = group.get("Speed_Bonus").asDouble().orDefault(0.0);
			double  stayTogetherRange = group.get("Stay_Together_Range").asDouble().min(0).orDefault(20.0);

			Map<String, Integer> members = new LinkedHashMap<>();

			MappingNode membersSection = group.get("Members").asMapping().orNull();
			if (membersSection != null) {
				NodeReader membersReader = NodeReader.of(membersSection, report);

				for (String typeId : membersReader.keys()) {
					members.put(typeId, membersReader.get(typeId).asInt().min(0).orDefault(1));
				}
			}

			result.put(groupId, new CivilianGroupConfig(groupId, displayName, hostile, healthBonus,
			                                            speedBonus, stayTogetherRange, members));
		}

		return result;
	}

	private RadioSettings loadShouts(NodeReader reader, ConfigReport report) {
		MappingNode shoutsSection = reader.get("Shouts").asMapping().orNull();
		NodeReader  shouts        = shoutsSection != null ? NodeReader.of(shoutsSection, report) : null;
		return RadioSettings.read(shouts, report, CiviliansConfig.DEFAULT_SHOUTS);
	}

	// ── Parse helpers ─────────────────────────────────────────────────────────

	private CivilianWearableConfig parseWearables(NodeReader typeReader, ConfigReport report) {
		MappingNode wearSection = typeReader.get("Wearables").asMapping().orNull();
		if (wearSection == null) return new CivilianWearableConfig("", "", "", "");

		NodeReader wear = NodeReader.of(wearSection, report);

		return new CivilianWearableConfig(
				wear.get("Helmet").asString().orDefault(""),
				wear.get("Chestplate").asString().orDefault(""),
				wear.get("Leggings").asString().orDefault(""),
				wear.get("Boots").asString().orDefault(""));
	}

	private CivilianDropConfig parseDrops(NodeReader typeReader, ConfigReport report) {
		MappingNode dropsSection = typeReader.get("Drops").asMapping().orNull();
		if (dropsSection == null) return new CivilianDropConfig(Collections.emptyList(), 0);

		NodeReader drops = NodeReader.of(dropsSection, report);

		List<CivilianDropConfig.DropEntry> entries = drops.get("Items").asList().ofStrings().orEmpty()
				.stream()
				.map(this::parseDropEntry)
				.toList();

		return new CivilianDropConfig(
				entries,
				drops.get("Experience").asDouble().min(0).orDefault(0.0));
	}

	/**
	 * Parses an optional trailing {@code @<chance>} suffix on a drop entry. {@code "material:BREAD@0.5"} → entry
	 * {@code "material:BREAD"} with chance {@code 0.5}. Missing/malformed suffix defaults to chance {@code 1.0}.
	 */
	private CivilianDropConfig.DropEntry parseDropEntry(String raw) {
		if (raw == null) return new CivilianDropConfig.DropEntry("", 1.0);

		int at = raw.lastIndexOf('@');
		if (at < 0) return new CivilianDropConfig.DropEntry(raw, 1.0);

		String entry  = raw.substring(0, at);
		String suffix = raw.substring(at + 1);
		try {
			double chance = Double.parseDouble(suffix);
			return new CivilianDropConfig.DropEntry(entry, Math.max(0.0, Math.min(chance, 1.0)));
		} catch (NumberFormatException ignored) {
			return new CivilianDropConfig.DropEntry(raw, 1.0);
		}
	}

	private CivilianAIBehaviorConfig parseAI(@Nullable MappingNode aiSection, ConfigReport report, String typeId) {
		if (aiSection == null) {
			return new CivilianAIBehaviorConfig(false, 0, false, 0, false, 0.0, 0.0, 0, NpcDifficulty.NORMAL, 16.0, 20,
			                                    CivilianAIBehaviorConfig.DEFAULT_TACTICS, NpcMeleeProfile.DEFAULT, defaultFireRateMultiplier,
			                                    RetreatSettings.DEFAULT);
		}

		NodeReader ai = NodeReader.of(aiSection, report);

		boolean wanderEnabled = dottedBool(ai, "Wander", "Enabled", report, false);
		int     wanderRange   = dottedInt(ai, "Wander", "Range", report, 15);

		boolean fleeEnabled = dottedBool(ai, "Flee_On_Damage", "Enabled", report, false);
		int     fleeRange   = dottedInt(ai, "Flee_On_Damage", "Flee_Range", report, 15);

		MappingNode combatSection = ai.get("Combat").asMapping().orNull();
		NodeReader  combat        = combatSection != null ? NodeReader.of(combatSection, report) : null;

		boolean combatEnabled = combat != null && combat.get("Enabled").asBool().orDefault(false);

		double attackDamage;
		double attackRange;
		int    attackIntervalTicks;

		if (combat == null) {
			attackDamage        = 2.0;
			attackRange         = 10.0;
			attackIntervalTicks = 20;
		} else if (combatEnabled) {
			// Combat is on, so these fields must be sensibly set — surface missing/bad values with locations.
			attackDamage        = combat.get("Attack_Damage").asDouble().min(0).required().orDefault(2.0);
			attackRange         = combat.get("Attack_Range").asDouble().min(0).required().orDefault(10.0);
			attackIntervalTicks = combat.get("Attack_Interval_Ticks").asInt().min(1).required().orDefault(20);
		} else {
			// Combat is off — values are inert; don't fire range errors on placeholder zeros.
			attackDamage        = combat.get("Attack_Damage").asDouble().orDefault(2.0);
			attackRange         = combat.get("Attack_Range").asDouble().orDefault(10.0);
			attackIntervalTicks = combat.get("Attack_Interval_Ticks").asInt().orDefault(20);
		}

		NpcDifficulty difficulty = parseDifficulty(combat == null ? null : combat.get("Difficulty").asString().orNull(),
		                                           "civilian type '" + typeId + "'");

		// Squad keys (0.11.0): sight range / faction hearing radius, and how long the squad may go without a sighting
		double alertRange    = combat == null ? 16.0 : combat.get("Alert_Range").asDouble().min(0).orDefault(16.0);
		int    searchSeconds = combat == null ? 20 : combat.get("Search_Seconds").asInt().min(0).orDefault(20);

		// Squad tactics (phase H12): formation arc / engagement, and melee reach/approach/damage falloff. The melee
		// cooldown is always the attack interval, never a separate key.
		TacticsConfig   tactics = parseTactics(combat, report);
		NpcMeleeProfile melee   = parseMelee(combat, report, attackIntervalTicks);
		double fireRateMultiplier = combat == null ? defaultFireRateMultiplier
				: combat.get("Fire_Rate_Multiplier").asDouble().min(0.01).orDefault(defaultFireRateMultiplier);
		MappingNode     retreatSection = combat == null ? null : combat.get("Retreat").asMapping().orNull();
		RetreatSettings retreat = RetreatSettings.read(retreatSection != null ? NodeReader.of(retreatSection, report)
		                                                                      : null, report, RetreatSettings.DEFAULT);

		return new CivilianAIBehaviorConfig(wanderEnabled, wanderRange, fleeEnabled, fleeRange,
		                                    combatEnabled, attackDamage, attackRange, attackIntervalTicks, difficulty,
		                                    alertRange, searchSeconds, tactics, melee, fireRateMultiplier, retreat,
		                                    parseRoles(combat, report, typeId));
	}

	/**
	 * {@code AI.Combat.Roles.<Name>}: the optional role overlay, by role name. Absent = no roles (every civilian of the
	 * type is plain). {@code Placement} is ANY, CENTER or FLANK, with FRONT (= CENTER) and BACK (= ANY) as the guard
	 * words; an unknown one is reported and keeps ANY. The firing band needs both {@code Ranged_Min} and
	 * {@code Ranged_Max}.
	 */
	private Map<String, NpcRole> parseRoles(@Nullable NodeReader combat, ConfigReport report, String typeId) {
		MappingNode rolesSection = combat == null ? null : combat.get("Roles").asMapping().orNull();
		if (rolesSection == null) return Map.of();

		NodeReader          roles  = NodeReader.of(rolesSection, report);
		Map<String, NpcRole> result = new LinkedHashMap<>();
		for (String name : roles.keys()) {
			MappingNode node = roles.get(name).asMapping().required().orNull();
			if (node == null) continue;
			NodeReader role = NodeReader.of(node, report);

			NpcFanPlacement placement    = NpcFanPlacement.ANY;
			String          rawPlacement = role.get("Placement").asString().orNull();
			if (rawPlacement != null) {
				String key = rawPlacement.trim().toUpperCase(Locale.ROOT);
				switch (key) {
					case "FRONT" -> placement = NpcFanPlacement.CENTER;
					case "BACK" -> placement = NpcFanPlacement.ANY;
					default -> {
						try {
							placement = NpcFanPlacement.valueOf(key);
						} catch (IllegalArgumentException e) {
							NodeReader.NodeAccess access = role.get("Placement");
							SourceLocation        where  = access.node() != null ? access.node().location()
							                                                     : role.mapping().location();
							report.add(Severity.WARNING, where,
							           "Types." + typeId + ".AI.Combat.Roles." + name + ".Placement",
							           "unknown Placement '" + rawPlacement + "' (ANY, CENTER, FLANK, FRONT or BACK), ANY used",
							           "config.enum");
						}
					}
				}
			}

			Double rangedMin = role.has("Ranged_Min") ? role.get("Ranged_Min").asDouble().min(0).max(64).orDefault(Double.NaN) : Double.NaN;
			Double rangedMax = role.has("Ranged_Max") ? role.get("Ranged_Max").asDouble().min(0).max(64).orDefault(Double.NaN) : Double.NaN;
			boolean band     = !rangedMin.isNaN() && !rangedMax.isNaN() && rangedMin < rangedMax;

			result.put(name, new NpcRole(name, name, placement, band ? rangedMin : null, band ? rangedMax : null,
			                             role.get("Health_Multiplier").asDouble().min(0.1).max(10).orDefault(1.0),
			                             role.get("Leader_Priority").asInt().orDefault(0), null, 1.0, 0, null,
			                             role.get("Block_Fraction").asDouble().min(0).max(1).orDefault(0.0),
			                             role.get("Block_Cone_Degrees").asDouble().min(0).max(360).orDefault(0.0),
			                             false, role.get("Commander").asBool().orDefault(false)));
		}
		return Collections.unmodifiableMap(result);
	}

	private TacticsConfig parseTactics(@Nullable NodeReader combat, ConfigReport report) {
		MappingNode tacticsSection = combat == null ? null : combat.get("Tactics").asMapping().orNull();
		NodeReader  tactics        = tacticsSection != null ? NodeReader.of(tacticsSection, report) : null;
		return TacticsConfig.read(tactics, report, CivilianAIBehaviorConfig.DEFAULT_TACTICS);
	}

	private NpcMeleeProfile parseMelee(@Nullable NodeReader combat, ConfigReport report, int cooldownTicks) {
		NpcMeleeProfile defaults    = NpcMeleeProfile.DEFAULT;
		MappingNode     meleeSection = combat == null ? null : combat.get("Melee").asMapping().orNull();
		if (meleeSection == null) {
			return new NpcMeleeProfile(defaults.reach(), defaults.approach(), Math.max(1, cooldownTicks),
			                           defaults.damageSpread(), defaults.edgeDamage());
		}

		NodeReader melee = NodeReader.of(meleeSection, report);
		return new NpcMeleeProfile(
				melee.get("Reach").asDouble().min(0).orDefault(defaults.reach()),
				melee.get("Approach").asDouble().min(0).orDefault(defaults.approach()),
				Math.max(1, cooldownTicks),
				melee.get("Damage_Spread").asDouble().orDefault(defaults.damageSpread()),
				melee.get("Edge_Damage").asDouble().orDefault(defaults.edgeDamage()));
	}

	private boolean dottedBool(NodeReader parent, String section, String key, ConfigReport report, boolean def) {
		MappingNode s = parent.get(section).asMapping().orNull();
		if (s == null) return def;
		return NodeReader.of(s, report).get(key).asBool().orDefault(def);
	}

	private int dottedInt(NodeReader parent, String section, String key, ConfigReport report, int def) {
		MappingNode s = parent.get(section).asMapping().orNull();
		if (s == null) return def;
		return NodeReader.of(s, report).get(key).asInt().orDefault(def);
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

	private EntityType parseEntityType(String name) {
		try {
			return EntityType.valueOf(name.toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return EntityType.VILLAGER;
		}
	}

	@Nullable
	private ItemStack parseItem(@Nullable String entry, @Nullable ItemParser itemParser) {
		if (entry == null || entry.isBlank()) return null;

		if (itemParser != null) return itemParser.parse(entry);

		try {
			Optional<XMaterial> xMat = XMaterial.matchXMaterial(entry.toUpperCase(Locale.ROOT));
			if (xMat.isPresent()) {
				Material mat = xMat.get().get();
				if (mat != null) return new ItemStack(mat);
			}
			return new ItemStack(Material.STICK);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}

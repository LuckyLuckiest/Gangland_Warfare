package org.luckyraven.gangland.copsncrooks.npc.police.config;

import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.npc.FieldCareSettings;
import org.luckyraven.gangland.npc.RetreatSettings;
import org.luckyraven.gangland.npc.radio.RadioSettings;
import org.luckyraven.keystone.npc.NpcMeleeProfile;
import org.luckyraven.keystone.npc.NpcNavigationConfig;
import org.luckyraven.keystone.npc.entity.SpawnConfigProvider;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Provides all cop-related configuration values.
 * <p>
 * Also implements {@link NpcNavigationConfig} and {@link SpawnConfigProvider} so the shared abstract layers can consume
 * cop config without any additional adapter.
 */
public interface CopConfigProvider extends NpcNavigationConfig, SpawnConfigProvider {

	/**
	 * Cop radio defaults, matching the shipped {@code cops.yml}'s own {@code Cops.Radio} block: this is also what
	 * {@link #getRadioSettings()} returns when a provider doesn't override it.
	 */
	RadioSettings COP_RADIO_DEFAULTS = new RadioSettings(true, 32.0, 64.0, 1500L, 1000L, 25L, 2,
			Map.ofEntries(
					Map.entry("Contact", 8000L), Map.entry("Contact_Lost", 8000L), Map.entry("Engage", 15000L),
					Map.entry("Push", 10000L), Map.entry("Flank_Left", 10000L), Map.entry("Flank_Right", 10000L),
					Map.entry("Reposition", 5000L), Map.entry("Search", 15000L), Map.entry("Route", 15000L),
					Map.entry("Route_High", 15000L), Map.entry("Route_Search", 15000L), Map.entry("Climb", 15000L), Map.entry("Stand_Down", 10000L),
					Map.entry("No_Route", 15000L), Map.entry("Check_Fire", 8000L), Map.entry("Reloading", 8000L),
					Map.entry("Man_Down", 5000L), Map.entry("Leader_Down", 5000L), Map.entry("Commander_Down", 5000L),
					Map.entry("Resisting", 10000L), Map.entry("Backup", 20000L), Map.entry("Responding", 5000L),
					Map.entry("Ack", 2000L),
					Map.entry("Regroup", 60000L), Map.entry("Regroup_Push", 60000L), Map.entry("Shots_Fired", 3000L),
					Map.entry("Fall_Back", 5000L), Map.entry("In_Cover", 10000L),
					// field care (CopFieldCare); milliseconds here, ticks (x50) in cops.yml's Cooldown_Ticks
					Map.entry("Hit", 5000L), Map.entry("Medic_Moving", 5000L), Map.entry("Covering_Fire", 10000L),
					Map.entry("Medic_Pinned", 8000L), Map.entry("Patched_Up", 5000L),
					// role lines and field-care follow-ups
					Map.entry("Overwatch_Set", 20000L), Map.entry("Marksman_Spotted", 8000L),
					Map.entry("Marksman_Lost", 8000L), Map.entry("Marksman_Reloading", 8000L), Map.entry("Shield_Up", 20000L),
					Map.entry("Flanking", 10000L), Map.entry("Commander_Orders", 20000L),
					Map.entry("Status_Check", 20000L),
					Map.entry("Pull_Back", 15000L),
					Map.entry("Medic_Treating", 10000L),
					// 0.16 dispatch, hand-off and perimeter lines
					Map.entry("Dispatch_En_Route", 30000L), Map.entry("Wipe_Refill", 0L), Map.entry("Handoff", 10000L),
					Map.entry("Post_Up", 5000L), Map.entry("Eyes_On", 3000L),
					Map.entry("Returning_To_Patrol", 60000L),
					// 0.20.0 street-crime lines (milliseconds; cops.yml Cooldown_Ticks x50)
					Map.entry("Caller_911", 5000L), Map.entry("Suspect_Description", 60000L),
					Map.entry("Tracker_Tagged", 30000L), Map.entry("Tracker_Ping", 20000L),
					Map.entry("Overwatch_Spotted", 10000L), Map.entry("Patrol_Sighting", 20000L),
					// 0.21.2: each silence and scene line is one announcement
					Map.entry("Officer_Report", 5000L), Map.entry("Radio_Check", 0L), Map.entry("Officer_Missing", 0L),
					Map.entry("Scene_Found", 0L), Map.entry("Scene_Suspect", 0L), Map.entry("Scene_Clear", 0L),
					// 0.23.0 K9 and chopper lines (milliseconds; cops.yml Cooldown_Ticks x50)
					Map.entry("K9_Attack", 10000L), Map.entry("K9_Track", 10000L), Map.entry("K9_Found", 5000L),
					Map.entry("K9_Recall", 10000L), Map.entry("K9_Back", 0L), Map.entry("K9_Overdue", 0L),
					Map.entry("K9_Down", 0L), Map.entry("Chopper_Up", 30000L), Map.entry("Chopper_Spotted", 10000L),
					Map.entry("Chopper_Lost", 15000L), Map.entry("Chopper_Down", 0L),
					// 0.24.0 car chase and arrest lines (milliseconds; cops.yml Cooldown_Ticks x50)
					Map.entry("Vehicle_Pursuit", 20000L), Map.entry("Suspect_Bailed", 10000L),
					Map.entry("Roadblock_Set", 10000L), Map.entry("Spikes_Hit", 0L), Map.entry("Pull_Over_Fled", 10000L),
					Map.entry("Out_Of_Car", 0L), Map.entry("Cuffing", 10000L), Map.entry("In_Custody", 0L)),
			Set.of("Contact", "Man_Down", "Leader_Down", "Commander_Down", "Backup", "Resisting", "Dispatch_Wanted",
			      "Escalate", "Stand_Down", "Fall_Back", "In_Cover", "Hit", "Patched_Up", "Marksman_Spotted",
			      "Dispatch_En_Route", "Wipe_Refill", "Handoff", "Post_Up",
			      "Overwatch_Spotted", "Caller_911", "Officer_Report", "Radio_Check", "Officer_Missing", "Scene_Found",
			      "Scene_Suspect", "Scene_Clear"),
			"BLOCK_NOTE_BLOCK_HAT", 0.4f, 1.8f);

	/**
	 * Returns the cop tier configuration for the given tier level.
	 *
	 * @param tier the tier number
	 *
	 * @return the tier config, or the highest available if tier exceeds max
	 */
	CopTierConfig getTierConfig(int tier);

	/**
	 * Returns the maximum configured tier number.
	 *
	 * @return the max tier
	 */
	int getMaxTier();

	/**
	 * Returns the number of cops to assign per wanted level.
	 *
	 * @return map of wanted level to cop count
	 */
	Map<Integer, Integer> getCopsPerWantedLevel();

	/**
	 * Returns the maximum number of cops allowed per player.
	 *
	 * @return the cap
	 */
	int getMaxCopsPerPlayer();

	/**
	 * Returns the tick rate at which AI should be evaluated.
	 *
	 * @return the AI tick rate
	 */
	int getAiTickRate();

	/**
	 * Returns the tick rate for spawn checks.
	 *
	 * @return the spawn check rate
	 */
	int getSpawnCheckRate();

	/**
	 * Returns the radius within which a cop can attempt to cuff a player.
	 *
	 * @return cuff radius in blocks
	 */
	double getCuffRadius();

	/**
	 * Returns the maximum number of cuff attempts before escalation.
	 *
	 * @return cuff attempt limit
	 */
	int getMaxCuffAttempts();

	/**
	 * Returns the cuffing cooldown in ticks.
	 *
	 * @return the cooldown duration in ticks
	 */
	int getCuffCooldownTicks();

	/**
	 * Returns the alert range in blocks.
	 *
	 * @return the range at which cops become alert
	 */
	double getAlertRange();

	/**
	 * Returns the combat engagement range in blocks.
	 *
	 * @return the combat range
	 */
	double getCombatRange();

	/**
	 * Returns the attack cooldown in ticks.
	 *
	 * @return cooldown ticks
	 */
	int getAttackCooldownTicks();

	/**
	 * Minimum distance from the player to spawn a cop (blocks).
	 */
	double getMinSpawnDistance();

	/**
	 * Maximum distance from the player to spawn a cop (blocks).
	 */
	double getMaxSpawnDistance();

	/**
	 * Minimum distance used during phase-1 (preferred-ring) spawn attempts (blocks).
	 */
	double getPhase1MinDistance();

	/**
	 * Distance the spawn ring radius shrinks per phase-2 iteration (blocks).
	 */
	double getSpawnRadiusShrinkStep();

	/**
	 * Vertical range searched above/below the player's Y level for valid ground (blocks).
	 */
	int getVerticalSearchRange();

	/**
	 * Y-offset applied to the player's Y when searching for spawn ground.
	 */
	int getSpawnYOffset();

	/**
	 * Minimum number of open horizontal sides required at a spawn position.
	 */
	int getMinOpenHorizontalSides();

	/**
	 * Maximum distance within which a registered spawner is preferred over a random position (blocks).
	 */
	double getSpawnerPreferenceRadius();

	/**
	 * Distance within which another player triggers the visibility check during despawn (blocks).
	 */
	double getVisibilityCheckDistance();

	/**
	 * Number of attempts in phase-1 (preferred ring, behind-player) of spawn location selection.
	 */
	int getSpawnPhase1Attempts();

	/**
	 * Number of attempts per shrink step in phase-2 of spawn location selection.
	 */
	int getSpawnPhase2Attempts();

	/**
	 * Ticks between navigation path recalculations.
	 */
	int getNavigationRecalculationTicks();

	/**
	 * AI ticks between movement-progress samples for stuck detection.
	 */
	int getStuckCheckIntervalTicks();

	/**
	 * Consecutive stuck samples before navigation is considered stuck.
	 */
	int getMaxStuckChecks();

	/**
	 * Consecutive stuck samples before navigation is considered permanently hopeless.
	 */
	int getMaxHopelessStuckChecks();

	/**
	 * Distance threshold below which a hopeless cop can still reach the target directly (blocks).
	 */
	double getHopelessCloseThreshold();

	/**
	 * Minimum distance the NPC must travel between samples to count as progress (blocks).
	 */
	double getMinProgressDistance();

	/**
	 * Minimum distance from the target for a ranged cop to hold position (blocks).
	 */
	double getRangedMinDistance();

	/**
	 * Maximum distance from the target for a ranged cop to hold position (blocks).
	 */
	double getRangedMaxDistance();

	/**
	 * Minimum number of AI ticks that must have elapsed from the last path request before a path-loss recovery re-path
	 * is allowed. Guards against requesting a new path before Citizens has finished computing the previous one
	 * (Citizens takes 1–2 ticks to start navigating after {@code setTarget} is called).
	 */
	int getMinRepathAfterLossTicks();

	/**
	 * Horizontal distance (blocks) from the target beyond which a pursuing cop gives up and returns.
	 */
	double getPursuitMaxDistance();

	/**
	 * Maximum AI ticks a cop spends in the PURSUING state before giving up and returning.
	 */
	int getPursuitMaxTicks();

	/**
	 * Maximum AI ticks a cop waits at the station before being force-despawned.
	 */
	int getMaxReturnTicks();

	/**
	 * Distance to a station at which the cop considers itself arrived and attempts despawn (blocks).
	 */
	double getStationArrivalDistance();

	/**
	 * {@code Cops.Return.Watched_Cap_Seconds} (0.21.1 r6): how long a player within 24 blocks watching a returning cop
	 * keeps it past {@code Max_Ticks}; 0 or less, no cap.
	 */
	default int getReturnWatchedCapSeconds() {
		return DEFAULT_RETURN_WATCHED_CAP_SECONDS;
	}

	/** {@code Cops.Return.Watched_Cap_Seconds} when the config sets none (0.21.1 r6, owner ruling). */
	int DEFAULT_RETURN_WATCHED_CAP_SECONDS = 60;

	/**
	 * Radius (blocks) the GUARDING cop tries to stay within from the cuffed player awaiting jail transit.
	 */
	default double getGuardRadius() {
		return 5.0;
	}

	/**
	 * Melee tuning shared by every tier's swings (reach, approach, damage falloff). A tier's own approach is then
	 * clamped below its {@code Cuff_Radius} at spawn time — see {@code CopNpcFactory#meleeFor}.
	 */
	default NpcMeleeProfile getMeleeProfile() {
		return NpcMeleeProfile.DEFAULT;
	}

	/** Police-radio delivery tuning ({@code Cops.Radio}). */
	default RadioSettings getRadioSettings() {
		return COP_RADIO_DEFAULTS;
	}

	/** Backup-request tuning ({@code Cops.Backup}). */
	default BackupSettings getBackupSettings() {
		return BackupSettings.DEFAULT;
	}

	/** Radio check-ins and silent officers ({@code Cops.Check_In}, 0.21.2). */
	default CheckInSettings getCheckInSettings() {
		return CheckInSettings.DEFAULT;
	}

	/** Squad regroup after casualties ({@code Cops.Regroup}). */
	default RegroupSettings getRegroupSettings() {
		return RegroupSettings.DEFAULT;
	}

	/** How far cops hear a shot ({@code Cops.Shot_Noise}). */
	default ShotNoiseSettings getShotNoiseSettings() {
		return ShotNoiseSettings.DEFAULT;
	}

	/** When a badly hurt cop breaks off to cover ({@code Cops.Retreat}). */
	default RetreatSettings getRetreatSettings() {
		return RetreatSettings.DEFAULT;
	}

	/** Cop callsigns ({@code Cops.Names}). */
	default CopNames getNames() {
		return CopNames.DEFAULT;
	}

	/** When a cop that cannot reach its suspect is recycled out of his view ({@code Cops.Stuck}). */
	default StuckSettings getStuckSettings() {
		return StuckSettings.DEFAULT;
	}

	/** Where a wanted level's cops come from and how long they take ({@code Cops.Dispatch}). */
	default DispatchSettings getDispatchSettings() {
		return DispatchSettings.DEFAULT;
	}

	/** The pause after a wiped squad before backup is dispatched ({@code Cops.Breather}). */
	default BreatherSettings getBreatherSettings() {
		return BreatherSettings.DEFAULT;
	}

	/** The pursuit hand-off when a suspect breaks contact ({@code Cops.Handoff}). */
	default HandoffSettings getHandoffSettings() {
		return HandoffSettings.DEFAULT;
	}

	/** The barricade standoff ({@code Cops.Standoff}). 0.21.0 */
	// 0.21.0
	default StandoffSettings getStandoffSettings() {
		return StandoffSettings.DEFAULT;
	}

	/** The stack-up and breach ({@code Cops.Breach}). 0.21.0 */
	// 0.21.0
	default BreachSettings getBreachSettings() {
		return BreachSettings.DEFAULT;
	}

	/** The containment perimeter around an out-of-sight suspect ({@code Cops.Perimeter}). */
	default PerimeterSettings getPerimeterSettings() {
		return PerimeterSettings.DEFAULT;
	}

	/**
	 * The tier id each {@link #getSquadComposition} entry of {@code wantedLevel} is spawned at ({@code "<Role>@<tier>"}),
	 * the same length as that composition; {@code 0} means the star's own tier. Empty when there is no composition.
	 */
	default List<Integer> getSquadTiers(int wantedLevel) {
		return List.of();
	}

	/** Hurt cops limping and bleeding, and medics patching them up ({@code Cops.Field_Care}). */
	default FieldCareSettings getFieldCareSettings() {
		return FieldCareSettings.DEFAULT;
	}

	/**
	 * The roles a squad hunting at {@code wantedLevel} fills, in order ({@code Squad_Composition} in
	 * copsncrooks/cop_roles.yml, see {@link CopRole#nextRole}); {@code null} with roles off, so every cop spawns as its plain
	 * tier.
	 */
	default @Nullable List<CopRole> getSquadComposition(int wantedLevel) {
		return null;
	}

	/** 0.20.0 block: the default when cops.yml omits it; the shipped cops.yml sets the values. */
	default PatrolSettings getPatrolSettings() {
		return PatrolSettings.DEFAULT;
	}

	/** 0.20.0 block: the default when cops.yml omits it; the shipped cops.yml sets the values. */
	default WarningSettings getWarningSettings() {
		return WarningSettings.DEFAULT;
	}

	/** 0.20.0 block: the default when cops.yml omits it; the shipped cops.yml sets the values. */
	default PullOverSettings getPullOverSettings() {
		return PullOverSettings.DEFAULT;
	}

	/** 0.20.0 block: the default when cops.yml omits it; the shipped cops.yml sets the values. */
	default TrackerSettings getTrackerSettings() {
		return TrackerSettings.DEFAULT;
	}

	/** 0.20.0 block: the default when cops.yml omits it; the shipped cops.yml sets the values. */
	default ScannerSettings getScannerSettings() {
		return ScannerSettings.DEFAULT;
	}

	/** 0.20.0 {@code Cops.Lookout.Enable}: a gang mate who is not wanted relays the police radio he hears. */
	default boolean isLookoutEnabled() {
		return true;
	}

	/** 0.20.0 block: the default when cops.yml omits it; the shipped cops.yml sets the values. */
	default SirenSettings getSirenSettings() {
		return SirenSettings.DEFAULT;
	}

	/** 0.20.0 block: the default when cops.yml omits it; the shipped cops.yml sets the values. */
	default SightSettings getSightSettings() {
		return SightSettings.DEFAULT;
	}

	/** 0.20.0 block: the default when cops.yml omits it; the shipped cops.yml sets the values. */
	default OverwatchSettings getOverwatchSettings() {
		return OverwatchSettings.DEFAULT;
	}

	/** 0.20.0 block: the default when cops.yml omits it; the shipped cops.yml sets the values. */
	default ScannerMapSettings getScannerMapSettings() {
		return ScannerMapSettings.DEFAULT;
	}

	/** 0.20.0 block: the default when cops.yml omits it; the shipped cops.yml sets the values. */
	default DisguiseSettings getDisguiseSettings() {
		return DisguiseSettings.DEFAULT;
	}

	/** 0.23.0 block: the default when cops.yml omits it. */
	default K9Settings getK9Settings() {
		return K9Settings.DEFAULT;
	}

	/** 0.23.0 block: the default when cops.yml omits it. */
	default ChopperSettings getChopperSettings() {
		return ChopperSettings.DEFAULT;
	}

	/** 0.23.0 block: the default when cops.yml omits it. */
	default MountedSettings getMountedSettings() {
		return MountedSettings.DEFAULT;
	}

	/** 0.23.1 block: the default when cops.yml omits it. */
	default PoliceCarSettings getPoliceCarSettings() {
		return PoliceCarSettings.DEFAULT;
	}
}

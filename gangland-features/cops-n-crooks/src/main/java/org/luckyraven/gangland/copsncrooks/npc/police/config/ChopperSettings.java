package org.luckyraven.gangland.copsncrooks.npc.police.config;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Police chopper ({@code Cops.Chopper}). @since 0.23.0
 * <p>
 * The compact constructor clamps out-of-range values (the parser reads them raw) and copies the parts list.
 * {@code health} (0.24.0, {@code Health}) is in weapon damage: every bullet, pellet, arrow or blast takes away its own
 * damage. Below 1 it is 1; NaN is the default {@value #DEFAULT_HEALTH}.
 */
public record ChopperSettings(boolean enabled, int minLevel, int secondMinLevel, double above, double orbitRadius,
                              double orbitSeconds, double spawnDistance, double beamRadius, double health,
                              double gunRange, int searchTimeBought, int crashSeconds, List<Part> parts,
                              @Nullable String model) {

	/** The 13 settings without a model key: absent, as a file with no {@code Model} gives. */
	public ChopperSettings(boolean enabled, int minLevel, int secondMinLevel, double above, double orbitRadius,
	                       double orbitSeconds, double spawnDistance, double beamRadius, double health, double gunRange,
	                       int searchTimeBought, int crashSeconds, List<Part> parts) {
		this(enabled, minLevel, secondMinLevel, above, orbitRadius, orbitSeconds, spawnDistance, beamRadius, health,
		     gunRange, searchTimeBought, crashSeconds, parts, null);
	}


	/** One model part: a vanilla item (material name kept as the string) at a pivot offset inside the chopper box. */
	public record Part(String material, int customModelData, double right, double up, double forward, boolean small) {

	}

	/** The shipped {@code Health}: 15 rifle bullets of 7, 5 full shotgun blasts of 8 pellets of 3, or about 2
	 * direct rockets (30 plus its blast, usually 23 to 45). */
	public static final double DEFAULT_HEALTH = 100.0;

	/** Matches the cops.yml defaults (0.23.0, with the 0.24.0 Health). */
	public static final ChopperSettings DEFAULT = new ChopperSettings(true, 3, 5, 25.0, 12.0, 30.0, 48.0, 24.0, DEFAULT_HEALTH, 96.0,
	                                                                  30, 8, List.of(
			new Part("GRAY_CONCRETE", 0, 0.0, 0.0, 0.0, false), new Part("GRAY_CONCRETE", 0, 0.0, 0.2, -1.4, true),
			new Part("IRON_TRAPDOOR", 0, 0.0, 0.9, 0.0, false)));

	public ChopperSettings {
		minLevel = Math.min(5, Math.max(1, minLevel));
		secondMinLevel = secondMinLevel <= 0 ? 0 : Math.min(5, Math.max(minLevel, secondMinLevel));
		above = Math.min(64.0, Math.max(8.0, above));
		orbitRadius = Math.min(48.0, Math.max(0.0, orbitRadius));
		orbitSeconds = Math.max(5.0, orbitSeconds);
		spawnDistance = Math.min(96.0, Math.max(16.0, spawnDistance));
		beamRadius = Math.max(1.0, beamRadius);
		health = Double.isNaN(health) ? DEFAULT_HEALTH : Math.max(1.0, health);
		gunRange = Math.max(8.0, gunRange);
		searchTimeBought = Math.max(0, searchTimeBought);
		crashSeconds = Math.max(1, crashSeconds);
		parts = parts == null ? List.of() : List.copyOf(parts);
	}
}

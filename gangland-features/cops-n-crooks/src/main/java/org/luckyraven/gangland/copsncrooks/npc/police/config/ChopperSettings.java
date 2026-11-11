package org.luckyraven.gangland.copsncrooks.npc.police.config;

import java.util.List;

/**
 * Police chopper ({@code Cops.Chopper}). @since 0.23.0
 * <p>
 * TDD skeleton: the clamps of the compact constructor are the green work of lane seam.
 */
public record ChopperSettings(boolean enabled, int minLevel, int secondMinLevel, double above, double orbitRadius,
                              double orbitSeconds, double spawnDistance, double beamRadius, int hitPoints,
                              double gunRange, int searchTimeBought, int crashSeconds, List<Part> parts) {

	/** One model part: a vanilla item (material name kept as the string) at a pivot offset inside the chopper box. */
	public record Part(String material, int customModelData, double right, double up, double forward, boolean small) {

	}

	/** Matches the 0.23.0 cops.yml defaults. */
	public static final ChopperSettings DEFAULT = new ChopperSettings(true, 3, 5, 25.0, 12.0, 30.0, 48.0, 24.0, 15, 96.0,
	                                                                  30, 8, List.of(
			new Part("GRAY_CONCRETE", 0, 0.0, 0.0, 0.0, false), new Part("GRAY_CONCRETE", 0, 0.0, 0.2, -1.4, true),
			new Part("IRON_TRAPDOOR", 0, 0.0, 0.9, 0.0, false)));
}

package org.luckyraven.gangland.copsncrooks.npc.police.config;

/**
 * Police cars ({@code Cops.Police_Cars}). TDD skeleton: DEFAULT is a neutral stub, no clamping yet. @since 0.23.1
 */
public record PoliceCarSettings(boolean enabled, int minLevel, String carType, int maxPerChase, double bailDistance,
                                double remountRadius, int freeCarSeconds) {

	/** TDD stub; the green chunk sets (true, 2, "sports_car", 2, 10.0, 24.0, 120). */
	public static final PoliceCarSettings DEFAULT = new PoliceCarSettings(false, 0, "", 0, 0.0, 0.0, 0);
}

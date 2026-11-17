package org.luckyraven.gangland.copsncrooks.npc.police.config;

/**
 * Police cars ({@code Cops.Police_Cars}); out-of-range values are clamped here, blank car type is {@code sports_car}.
 * @since 0.23.1
 */
public record PoliceCarSettings(boolean enabled, int minLevel, String carType, int maxPerChase, double bailDistance,
                                double remountRadius, int freeCarSeconds) {

	/** Police cars are on by default. */
	public static final PoliceCarSettings DEFAULT = new PoliceCarSettings(true, 2, "sports_car", 2, 10.0, 24.0, 120);

	public PoliceCarSettings {
		minLevel = Math.min(5, Math.max(1, minLevel));
		maxPerChase = Math.min(6, Math.max(0, maxPerChase));
		bailDistance = Math.min(32.0, Math.max(4.0, bailDistance));
		remountRadius = Math.min(64.0, Math.max(0.0, remountRadius));
		freeCarSeconds = Math.max(10, freeCarSeconds);
		carType = carType == null || carType.isBlank() ? "sports_car" : carType;
	}
}

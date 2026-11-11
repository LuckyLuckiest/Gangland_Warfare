package org.luckyraven.gangland.copsncrooks.npc.police.config;

/**
 * Police dog ({@code Cops.K9}). @since 0.23.0
 * <p>
 * TDD skeleton: the clamps of the compact constructor are the green work of lane seam.
 */
public record K9Settings(boolean enabled, int minLevel, double health, double speed, double biteDamage,
                         double attackRange, double barkRadius, int scentSeconds, int checkIntervalSeconds,
                         int returnSeconds, int overdueSeconds, double answerRadius) {

	/** Matches the 0.23.0 cops.yml defaults. */
	public static final K9Settings DEFAULT = new K9Settings(true, 2, 20.0, 1.35, 4.0, 24.0, 6.0, 60, 5, 40, 20, 32.0);
}

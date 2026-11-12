package org.luckyraven.gangland.copsncrooks.npc.police.config;

/**
 * Police dog ({@code Cops.K9}). @since 0.23.0
 */
public record K9Settings(boolean enabled, int minLevel, double health, double speed, double biteDamage,
                         double attackRange, double barkRadius, int scentSeconds, int checkIntervalSeconds,
                         int returnSeconds, int overdueSeconds, double answerRadius) {

	/** Matches the 0.23.0 cops.yml defaults. */
	public static final K9Settings DEFAULT = new K9Settings(true, 2, 20.0, 1.35, 4.0, 24.0, 6.0, 60, 5, 40, 20, 32.0);

	public K9Settings {
		minLevel = Math.min(5, Math.max(1, minLevel));
		health = Math.max(1.0, health);
		speed = Math.min(3.0, Math.max(0.1, speed));
		biteDamage = Math.max(0.0, biteDamage);
		attackRange = Math.max(1.0, attackRange);
		barkRadius = Math.max(0.5, barkRadius);
		scentSeconds = Math.min(300, Math.max(5, scentSeconds));
		checkIntervalSeconds = Math.max(1, checkIntervalSeconds);
		returnSeconds = Math.max(returnSeconds, checkIntervalSeconds);
		overdueSeconds = Math.max(overdueSeconds, checkIntervalSeconds);
		answerRadius = Math.max(0.0, answerRadius);
	}
}

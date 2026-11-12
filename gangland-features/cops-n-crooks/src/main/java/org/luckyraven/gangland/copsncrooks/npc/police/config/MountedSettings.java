package org.luckyraven.gangland.copsncrooks.npc.police.config;

/**
 * Mounted units ({@code Cops.Mounted}). @since 0.23.0
 */
public record MountedSettings(boolean enabled, int minLevel, double speed, double knockOffChance, int freeHorseSeconds) {

	/** Matches the 0.23.0 cops.yml defaults. */
	public static final MountedSettings DEFAULT = new MountedSettings(true, 2, 1.6, 0.25, 120);

	public MountedSettings {
		minLevel = Math.min(5, Math.max(1, minLevel));
		speed = Math.min(3.0, Math.max(0.1, speed));
		knockOffChance = Math.min(1.0, Math.max(0.0, knockOffChance));
		freeHorseSeconds = Math.max(10, freeHorseSeconds);
	}
}

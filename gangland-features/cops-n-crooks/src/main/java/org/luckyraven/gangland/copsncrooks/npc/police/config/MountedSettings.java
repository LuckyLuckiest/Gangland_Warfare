package org.luckyraven.gangland.copsncrooks.npc.police.config;

/**
 * Mounted units ({@code Cops.Mounted}); {@code remountRadius} is how far (blocks) a dismounted cop goes back to his
 * waiting horse. @since 0.23.0
 */
public record MountedSettings(boolean enabled, int minLevel, double speed, double knockOffChance, int freeHorseSeconds,
                              double remountRadius) {

	/** Matches the 0.23.0 cops.yml defaults. */
	public static final MountedSettings DEFAULT = new MountedSettings(true, 2, 1.6, 0.25, 120, 24.0);

	public MountedSettings {
		minLevel = Math.min(5, Math.max(1, minLevel));
		speed = Math.min(3.0, Math.max(0.1, speed));
		knockOffChance = Math.min(1.0, Math.max(0.0, knockOffChance));
		freeHorseSeconds = Math.max(10, freeHorseSeconds);
		remountRadius = Math.min(64.0, Math.max(0.0, remountRadius));
	}
}

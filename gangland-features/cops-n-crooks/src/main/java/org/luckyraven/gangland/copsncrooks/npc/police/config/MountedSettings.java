package org.luckyraven.gangland.copsncrooks.npc.police.config;

/**
 * Mounted units ({@code Cops.Mounted}). @since 0.23.0
 * <p>
 * TDD skeleton: the clamps of the compact constructor are the green work of lane seam.
 */
public record MountedSettings(boolean enabled, int minLevel, double speed, double knockOffChance, int freeHorseSeconds) {

	/** Matches the 0.23.0 cops.yml defaults. */
	public static final MountedSettings DEFAULT = new MountedSettings(true, 2, 1.6, 0.25, 120);
}

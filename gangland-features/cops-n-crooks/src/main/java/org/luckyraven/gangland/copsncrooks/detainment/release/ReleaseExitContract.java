package org.luckyraven.gangland.copsncrooks.detainment.release;

import org.bukkit.Location;
import org.jetbrains.annotations.Nullable;

/**
 * Resolves the teleport target used when releasing a player from jail. Implementations should try the jail's configured
 * exit first, then the fallback waypoint named in {@code Settings}, then a final world-spawn fallback.
 */
public interface ReleaseExitContract {

	@Nullable
	Location resolveExit(int jailId);

	/**
	 * The exit chain without a jail: global exit, {@code Detainment.Fallback_Exit_Waypoint}, any waypoint; {@code null}
	 * when none exists (the caller then uses the spawn of the player's world).
	 *
	 * @since 0.23.2
	 */
	@Nullable
	Location resolveFallbackExit();
}

package org.luckyraven.gangland.copsncrooks.listener.hunter;

import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.copsncrooks.hunter.license.CaptureWindows;

/**
 * 0.22.0 C-72: opens the capture window on the licensed hunter's lethal hit and holds the target still inside it.
 * <p>
 * SKELETON (pre-gate red tests): chunk C72-B implements the handlers (HIGH priority, below the core's HIGHEST downing).
 *
 * @since 0.22.0
 */
public class CaptureWindowListener implements Listener {

	public CaptureWindowListener(CaptureWindows windows, HunterSettings.Loader settings) {
	}

	/** The lethal hit opens the window (cancelled); a hit into or out of an open window is cancelled. */
	public void onHit(EntityDamageByEntityEvent event) {
		throw new UnsupportedOperationException("C-72 capture window listener: not implemented");
	}

	/** Environment damage into an open window is cancelled. */
	public void onDamage(EntityDamageEvent event) {
		throw new UnsupportedOperationException("C-72 capture window listener: not implemented");
	}

	/** A target who walks, is moved by command or by teleport inside the window stays put. */
	public void onMove(PlayerMoveEvent event) {
		throw new UnsupportedOperationException("C-72 capture window listener: not implemented");
	}

	public void onCommand(PlayerCommandPreprocessEvent event) {
		throw new UnsupportedOperationException("C-72 capture window listener: not implemented");
	}

	public void onTeleport(PlayerTeleportEvent event) {
		throw new UnsupportedOperationException("C-72 capture window listener: not implemented");
	}

	/** Target quits: TARGET_QUIT; hunter quits: HUNTER_QUIT. */
	public void onQuit(PlayerQuitEvent event) {
		throw new UnsupportedOperationException("C-72 capture window listener: not implemented");
	}

	/** The hunter dies: HUNTER_DIED. */
	public void onDeath(PlayerDeathEvent event) {
		throw new UnsupportedOperationException("C-72 capture window listener: not implemented");
	}
}

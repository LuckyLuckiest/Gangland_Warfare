package org.luckyraven.gangland.copsncrooks.listener.hunter;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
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
import org.luckyraven.keystone.bean.listener.ListenerHandler;

import java.util.UUID;

/**
 * 0.22.0 C-72: opens the capture window on the licensed hunter's lethal hit and holds the target still inside it.
 * <p>
 * The lethal hit is caught at {@code NORMAL}, before the core's {@code HIGH} EntityDamageListener, so the core never credits
 * the hit: the window opens only when the core could not leave the target capturable ({@link CaptureWindows#open} decides), and a
 * refused window leaves the hit alone. Inside the window the target takes no damage, deals none, and neither walks, runs
 * a command nor teleports; a quit or the hunter's death ends it.
 *
 * @since 0.22.0
 */
@ListenerHandler
public class CaptureWindowListener implements Listener {

	private final CaptureWindows        windows;
	private final HunterSettings.Loader settings;

	public CaptureWindowListener(CaptureWindows windows, HunterSettings.Loader settings) {
		this.windows  = windows;
		this.settings = settings;
	}

	/** The lethal hit opens the window (cancelled); a hit into or out of an open window is cancelled. */
	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onHit(EntityDamageByEntityEvent event) {
		Player attacker = attacker(event.getDamager());
		Entity victim   = event.getEntity();

		if (windows.isOpen(victim.getUniqueId()) || attacker != null && windows.isOpen(attacker.getUniqueId())) {
			event.setCancelled(true);
			return;
		}
		if (attacker == null || !(victim instanceof Player target) || isNpc(target)
		    || isNpc(attacker) || !settings.get().license().enabled()
		    || target.getHealth() - event.getFinalDamage() > 0) {
			return;
		}

		if (windows.open(attacker, target)) {
			event.setCancelled(true);
		}
	}

	/** Environment damage into an open window is cancelled. */
	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onDamage(EntityDamageEvent event) {
		if (windows.isOpen(event.getEntity().getUniqueId())) {
			event.setCancelled(true);
		}
	}

	/** A target who walks inside the window stays put; turning his head is free. */
	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onMove(PlayerMoveEvent event) {
		Location from = event.getFrom();
		Location to   = event.getTo();
		if (to == null || !windows.isOpen(event.getPlayer().getUniqueId())) {
			return;
		}

		if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
			event.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onCommand(PlayerCommandPreprocessEvent event) {
		if (windows.isOpen(event.getPlayer().getUniqueId())) {
			event.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onTeleport(PlayerTeleportEvent event) {
		if (windows.isOpen(event.getPlayer().getUniqueId())) {
			event.setCancelled(true);
		}
	}

	/** Target quits: TARGET_QUIT; hunter quits: HUNTER_QUIT. */
	@EventHandler
	public void onQuit(PlayerQuitEvent event) {
		UUID id = event.getPlayer().getUniqueId();
		windows.close(id, CaptureWindows.Exit.TARGET_QUIT);
		windows.closeByHunter(id, CaptureWindows.Exit.HUNTER_QUIT);
	}

	/** The hunter dies: HUNTER_DIED. */
	@EventHandler
	public void onDeath(PlayerDeathEvent event) {
		windows.closeByHunter(event.getEntity().getUniqueId(), CaptureWindows.Exit.HUNTER_DIED);
	}

	/** Citizens marks its NPC entities with the {@code NPC} metadata; asking it needs no Citizens class (soft dependency). */
	private static boolean isNpc(Player player) {
		return player.hasMetadata("NPC");
	}

	/** The player behind a hit: the damager itself, or the shooter of a projectile. */
	private static Player attacker(Entity damager) {
		if (damager instanceof Player player) {
			return player;
		}
		if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
			return shooter;
		}
		return null;
	}
}

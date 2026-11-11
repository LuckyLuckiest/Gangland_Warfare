package org.luckyraven.gangland.copsncrooks.listener.hunter;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.luckyraven.gangland.civilians.events.CivilianDeathEvent;
import org.luckyraven.gangland.copsncrooks.hunter.HunterDispatcher;
import org.luckyraven.gangland.core.downed.PlayerDownedEvent;
import org.luckyraven.gangland.core.events.wanted.WantedLevelChangeEvent;
import org.luckyraven.gangland.core.wanted.WantedCause;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * 0.22.0 P-HUNT-6: the events that end a posse or feed it. Stars landing stand it down, the mark quitting despawns it,
 * the mark dying or going down ends it, the last hunter dying wipes it; a hit on a hunter lets the attacker be fought.
 *
 * @since 0.22.0
 */
@ListenerHandler
public class HunterLifecycleListener implements Listener {

	private final HunterDispatcher dispatcher;

	public HunterLifecycleListener(HunterDispatcher dispatcher) {
		this.dispatcher = dispatcher;
	}

	/** Stars landed on the mark (a RESTORE cause is a relog, not a new star): the posse stands down. */
	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onWantedLevelChange(WantedLevelChangeEvent event) {
		if (event.getCause() == WantedCause.RESTORE || event.getNewLevel() < 1) {
			return;
		}
		dispatcher.end(event.getPlayer().getUniqueId(), HunterDispatcher.End.STOOD_DOWN);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onQuit(PlayerQuitEvent event) {
		dispatcher.end(event.getPlayer().getUniqueId(), HunterDispatcher.End.QUIT);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onDeath(PlayerDeathEvent event) {
		dispatcher.end(event.getEntity().getUniqueId(), HunterDispatcher.End.DEATH);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onDowned(PlayerDownedEvent event) {
		dispatcher.end(event.getPlayer().getUniqueId(), HunterDispatcher.End.DEATH);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onHunterDeath(CivilianDeathEvent event) {
		dispatcher.onHunterDeath(event.getCivilianNpc());
	}

	/** The damager is the shooter when a projectile hit; a hit on a non-hunter is ignored by the dispatcher. */
	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onHunterDamaged(EntityDamageByEntityEvent event) {
		Entity attacker = event.getDamager();
		if (attacker instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter) {
			attacker = shooter;
		}
		dispatcher.onHunterDamaged(event.getEntity(), attacker);
	}
}

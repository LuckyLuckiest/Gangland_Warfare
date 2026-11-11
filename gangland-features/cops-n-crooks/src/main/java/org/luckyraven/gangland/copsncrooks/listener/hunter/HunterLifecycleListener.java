package org.luckyraven.gangland.copsncrooks.listener.hunter;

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
		throw new UnsupportedOperationException("TDD stub");
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onQuit(PlayerQuitEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onDeath(PlayerDeathEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onDowned(PlayerDownedEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onHunterDeath(CivilianDeathEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The damager is the shooter when a projectile hit; a hit on a non-hunter is ignored by the dispatcher. */
	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onHunterDamaged(EntityDamageByEntityEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}
}

package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.luckyraven.bartizan.api.event.WeaponRaytraceImpactEvent;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.mounted.MountedUnits;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * T-1081 (council C-105): a cop's own fire never hurts a police horse or the K9 dog. Scaffold: the handlers are added by
 * the fix chunk (cancel EntityDamageByEntityEvent and WeaponRaytraceImpactEvent from a cop NPC onto a police unit or horse).
 *
 * @since 0.23.0
 */
@ListenerHandler
public class PoliceAnimalFireListener implements Listener {

	private final CopManager   copManager;
	private final MountedUnits mounted;

	public PoliceAnimalFireListener(CopManager copManager, MountedUnits mounted) {
		this.copManager = copManager;
		this.mounted    = mounted;
	}

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onDamage(EntityDamageByEntityEvent event) {
		// scaffold: the fix chunk fills this
	}

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onWeaponImpact(WeaponRaytraceImpactEvent event) {
		// scaffold: the fix chunk fills this
	}
}

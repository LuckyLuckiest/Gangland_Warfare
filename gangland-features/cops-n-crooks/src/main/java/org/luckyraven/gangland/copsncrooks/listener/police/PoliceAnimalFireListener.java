package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.luckyraven.bartizan.api.event.WeaponRaytraceImpactEvent;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.mounted.MountedUnits;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * T-1081 (council C-105), widened by T-1084: no NPC's fire ever hurts a police horse or the K9 dog. Cancels
 * EntityDamageByEntityEvent and WeaponRaytraceImpactEvent when any NPC (cop, bounty hunter, civilian) fires onto a
 * police unit or police horse. A player's hit is never cancelled here.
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
		Entity damager = event.getDamager();
		Entity source  = damager instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter
		                 ? shooter
		                 : damager;
		if (isNpcFireOnPoliceAnimal(event.getEntity(), source)) {
			event.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onWeaponImpact(WeaponRaytraceImpactEvent event) {
		if (isNpcFireOnPoliceAnimal(event.getHitEntity(), event.getShooter())) {
			event.setCancelled(true);
		}
	}

	private boolean isNpcFireOnPoliceAnimal(Entity victim, Entity shooter) {
		if (victim == null || shooter == null) {
			return false;
		}
		boolean policeAnimal = copManager.isPoliceUnit(victim) || mounted.isPoliceHorse(victim);
		return policeAnimal && shooter.hasMetadata("NPC");
	}

}

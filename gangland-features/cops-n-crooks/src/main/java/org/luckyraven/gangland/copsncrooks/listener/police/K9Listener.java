package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.luckyraven.gangland.copsncrooks.npc.police.k9.K9Controller;
import org.luckyraven.gangland.copsncrooks.npc.police.k9.K9Unit;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.npc.NpcSupport;

/**
 * Hits on and deaths of the police dog. A hit by a player (or a projectile a player shot) alerts the handler; a Citizens
 * NPC player never counts as an attacker. The dog's death is reported with its killer and leaves no drops and no XP.
 */
@ListenerHandler
public class K9Listener implements Listener {

	private final K9Controller k9;

	public K9Listener(K9Controller k9) {
		this.k9 = k9;
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onDamage(EntityDamageByEntityEvent event) {
		K9Unit unit = k9.unitOfDog(event.getEntity());
		if (unit == null) return;

		Player attacker = attacker(event.getDamager());
		if (attacker == null) return;

		k9.onDogHit(unit, attacker);
	}

	// LOWEST: Citizens despawns the NPC at LOW, so the unit must still resolve here.
	@EventHandler(priority = EventPriority.LOWEST)
	public void onDeath(EntityDeathEvent event) {
		K9Unit unit = k9.unitOfDog(event.getEntity());
		if (unit == null) return;

		Player killer = event.getEntity().getKiller();
		if (killer != null && NpcSupport.isNpc(killer)) killer = null;

		event.getDrops().clear();
		event.setDroppedExp(0);
		k9.onDogDeath(unit, killer);
	}

	private static Player attacker(Entity damager) {
		Object source = damager instanceof Projectile projectile ? projectile.getShooter() : damager;
		if (!(source instanceof Player player)) return null;
		return NpcSupport.isNpc(player) ? null : player;
	}
}

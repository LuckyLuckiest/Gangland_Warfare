package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.luckyraven.gangland.copsncrooks.npc.police.k9.K9Controller;

/** TDD skeleton (0.23.0 k9-bind): hits on and deaths of the police dog. */
public class K9Listener implements Listener {

	private final K9Controller k9;

	public K9Listener(K9Controller k9) {
		this.k9 = k9;
	}

	void onDamage(EntityDamageByEntityEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	void onDeath(EntityDeathEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}
}

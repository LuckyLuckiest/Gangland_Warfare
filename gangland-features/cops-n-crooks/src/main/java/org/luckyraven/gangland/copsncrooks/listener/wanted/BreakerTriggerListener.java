package org.luckyraven.gangland.copsncrooks.listener.wanted;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.luckyraven.bartizan.api.event.WeaponRaytraceImpactEvent;
import org.luckyraven.gangland.copsncrooks.place.breaker.BreakerService;
import org.luckyraven.gangland.copsncrooks.place.breaker.BreakerSettings;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * 0.22.0 lane breakers (SPEC-0.22.0 section 13): an arrow or an uncancelled Bartizan bullet hitting a breaker's
 * trigger block fires it; the cosmetic falling blocks never land.
 */
@ListenerHandler
public class BreakerTriggerListener implements Listener {

	private final BreakerService         service;
	private final BreakerSettings.Source settings;

	public BreakerTriggerListener(BreakerService service, BreakerSettings.Source settings) {
		this.service  = service;
		this.settings = settings;
	}

	@EventHandler(ignoreCancelled = true)
	public void onProjectileHit(ProjectileHitEvent event) {
		// TDD stub: the lane's listener chunk fires the breaker.
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onBulletImpact(WeaponRaytraceImpactEvent event) {
		// TDD stub: the lane's listener chunk fires the breaker.
	}

	@EventHandler(priority = EventPriority.HIGHEST)
	public void onFallingBlockLand(EntityChangeBlockEvent event) {
		// TDD stub: the lane's listener chunk cancels the landing.
	}
}

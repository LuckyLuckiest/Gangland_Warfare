package org.luckyraven.gangland.copsncrooks.listener.wanted;

import org.bukkit.block.Block;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.projectiles.ProjectileSource;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.bartizan.api.event.WeaponRaytraceImpactEvent;
import org.luckyraven.gangland.copsncrooks.place.breaker.BreakerService;
import org.luckyraven.gangland.copsncrooks.place.breaker.BreakerService.Cause;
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
		if (!(event.getEntity() instanceof AbstractArrow arrow)) return;
		BreakerSettings current = settings.get();
		if (!current.enabled() || !current.arrowTrigger()) return;
		fireTrigger(event.getHitBlock(), arrow.getShooter(), Cause.ARROW);
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onBulletImpact(WeaponRaytraceImpactEvent event) {
		BreakerSettings current = settings.get();
		if (event.isCancelled() || !current.enabled() || !current.bulletTrigger()) return;
		fireTrigger(event.getHitBlock(), event.getShooter(), Cause.BULLET);
	}

	@EventHandler(priority = EventPriority.HIGHEST)
	public void onFallingBlockLand(EntityChangeBlockEvent event) {
		if (!(event.getEntity() instanceof FallingBlock faller)) return;
		if (!faller.hasMetadata(BreakerService.FALLING_TAG)) return;
		event.setCancelled(true);
		faller.remove();
	}

	private void fireTrigger(@Nullable Block block, @Nullable ProjectileSource shooter, Cause cause) {
		if (block == null) return;
		String name = service.breakerAt(block);
		if (name == null) return;
		service.fire(name, shooter instanceof Player player ? player : null, cause);
	}

}

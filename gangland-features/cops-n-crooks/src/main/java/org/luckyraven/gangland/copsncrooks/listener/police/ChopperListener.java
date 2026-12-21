package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.luckyraven.bartizan.api.event.WeaponShootEvent;
import org.luckyraven.bartizan.api.weapon.WeaponType;
import org.luckyraven.gangland.copsncrooks.npc.police.chopper.ChopperController;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.flight.FlightBodyHitEvent;
import org.luckyraven.keystone.npc.NpcSupport;

/**
 * Turns a vanilla hit on the chopper ({@link FlightBodyHitEvent}), a Bartizan gun shot and a quit into
 * {@link ChopperController} calls (0.23.0 chopper-bind, DESIGN-flight 15).
 *
 * @since 0.23.0
 */
@ListenerHandler
public class ChopperListener implements Listener {

	private final ChopperController controller;

	public ChopperListener(ChopperController controller) {
		this.controller = controller;
	}

	@EventHandler
	public void onHit(FlightBodyHitEvent event) {
		Entity damager = event.getDamager();
		if (damager == null) {
			return;
		}

		Player shooter = shooterOf(damager);
		if (shooter == null || NpcSupport.isNpc(shooter)) {
			return;
		}

		// the controller counts one hit per damage source and body per tick, shared with the ray-target path: a
		// player damager (a Bartizan blast, melee) is the shooter's source, an arrow is its own
		controller.onHit(shooter, event.getBody().id(), damager.getUniqueId());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onShot(WeaponShootEvent event) {
		if (!(event.getShooter() instanceof Player shooter) || NpcSupport.isNpc(shooter)) {
			return;
		}
		if (event.getWeapon() == null || event.getWeapon().getCategory() != WeaponType.GUN) {
			return;
		}

		if (controller.rayTargetsRegistered()) {
			return;
		}

		Location eye = shooter.getEyeLocation();
		controller.onShot(shooter, eye, eye.getDirection());
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent event) {
		controller.onQuit(event.getPlayer());
	}

	private static Player shooterOf(Entity damager) {
		if (damager instanceof Player player) {
			return player;
		}
		if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player player) {
			return player;
		}
		return null;
	}
}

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
import org.luckyraven.bartizan.api.weapon.GunWeapon;
import org.luckyraven.bartizan.api.weapon.Weapon;
import org.luckyraven.bartizan.api.weapon.WeaponType;
import org.luckyraven.gangland.copsncrooks.npc.police.chopper.ChopperController;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.flight.FlightBodyHitEvent;
import org.luckyraven.keystone.npc.NpcSupport;

/**
 * Turns a vanilla hit on the chopper ({@link FlightBodyHitEvent}, with its Bukkit damage), a Bartizan gun shot (its
 * base damage, only without ray targets) and a quit into {@link ChopperController} calls (0.23.0 chopper-bind,
 * DESIGN-flight 15; damage, 0.24.0).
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

		// one event per damaged part: the controller takes the largest damage once per damage source and body per
		// tick. A player damager (a Bartizan blast, melee) is the shooter's source, an arrow is its own. A Bartizan
		// bullet never arrives here: its entity scan skips armor stands, so it reaches the body only as a ray target.
		controller.onHit(shooter, event.getBody().id(), damager.getUniqueId(), event.getDamage());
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

		// before Bartizan 0.6.3: one hit per trigger pull with the gun's base damage (no pellets, no distance drop)
		Location eye = shooter.getEyeLocation();
		controller.onShot(shooter, eye, eye.getDirection(), baseDamage(event.getWeapon()));
	}

	/** A gun's projectile damage before any distance drop; 0 for a weapon that carries none. */
	private static double baseDamage(Weapon weapon) {
		return weapon instanceof GunWeapon gun && gun.getProjectileData() != null ? gun.getProjectileData().getDamage()
		                                                                          : 0.0;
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

package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.Location;
import org.bukkit.World;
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
import org.luckyraven.keystone.flight.FlightBody;
import org.luckyraven.keystone.flight.FlightBodyHitEvent;
import org.luckyraven.keystone.npc.NpcSupport;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Turns a vanilla hit on the chopper ({@link FlightBodyHitEvent}), a Bartizan gun shot and a quit into
 * {@link ChopperController} calls (0.23.0 chopper-bind, DESIGN-flight 15).
 *
 * @since 0.23.0
 */
@ListenerHandler
public class ChopperListener implements Listener {

	private final ChopperController controller;

	// ponytail: per-tick dedupe set, cleared on the first hit of each game tick; no cross-tick state kept
	private long lastTick = Long.MIN_VALUE;
	private final Set<List<UUID>> seen = new HashSet<>();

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

		FlightBody body = event.getBody();
		if (!firstHitThisTick(body, damager)) {
			return;
		}

		controller.onHit(shooter, body.id());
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

	/**
	 * One damage source sweeping several parts of a body in one game tick is one hit point (C-63, D-23-42). A body
	 * with no location or world cannot be placed in a tick, so every hit counts.
	 */
	private boolean firstHitThisTick(FlightBody body, Entity damager) {
		Location at = body.location();
		World world = at == null ? null : at.getWorld();
		if (world == null) {
			return true;
		}

		long tick = world.getGameTime();
		if (tick != lastTick) {
			seen.clear();
			lastTick = tick;
		}
		return seen.add(List.of(body.id(), damager.getUniqueId()));
	}
}

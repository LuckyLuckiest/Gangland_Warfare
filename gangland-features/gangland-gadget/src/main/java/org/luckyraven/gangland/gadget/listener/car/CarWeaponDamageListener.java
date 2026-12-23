package org.luckyraven.gangland.gadget.listener.car;

import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.bean.autowire.AutowireTarget;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;
import org.luckyraven.bartizan.api.event.WeaponEntityDamageEvent;
import org.luckyraven.bartizan.api.event.WeaponRaytraceImpactEvent;
import org.luckyraven.bartizan.api.event.WeaponShootEvent;
import org.luckyraven.bartizan.api.weapon.MeleeWeapon;
import org.luckyraven.bartizan.api.weapon.Weapon;

import java.util.UUID;

/**
 * The two Bartizan-event-typed handlers extracted from {@code CarDamageListener} (B2/B6, WS7 G5): {@code
 * condition = "isBartizanAvailable"} means Keystone's listener scan never instantiates or reflects on this class
 * when Bartizan is absent — {@code module.yml} no longer fail-fasts on {@code Plugins: [Bartizan]}, so this is now
 * the only thing standing between an absent Bartizan and a {@code NoClassDefFoundError} on these two event types.
 * No {@code @Bean} method (B6) — auto-scanned and constructor-injected like {@code CarDamageListener} itself.
 */
@ListenerHandler(condition = "isBartizanAvailable")
@RequiredArgsConstructor
@AutowireTarget({CarService.class, CarDamageState.class})
public class CarWeaponDamageListener implements Listener {

	private final CarService     carService;
	private final CarDamageState carDamageState;

	@EventHandler(priority = EventPriority.NORMAL)
	public void onWeaponEntityDamage(WeaponEntityDamageEvent event) {
		UUID           entityUUID = event.getEntity().getUniqueId();
		VehicleSession session    = carService.getVehicleRegistry().getByEntity(entityUUID);
		ParkedVehicle  parked     = carService.getParkedVehicle(entityUUID);
		if (session == null && parked == null) return;

		if (event.kind() == WeaponEntityDamageEvent.DamageKind.EXPLOSION) {
			carDamageState.markRecentWeaponExplosionDamage(entityUUID);
			Bukkit.getScheduler().runTaskLater(carService.getPlugin(),
			                                   () -> carDamageState.consumeRecentWeaponExplosionDamage(entityUUID), 1L);
		}

		int damage = Math.max(1, (int) Math.ceil(event.getDamage()));
		CarDamageMath.applyDamage(entityUUID, session, parked, damage, carService);
	}

	/**
	 * Refuses the shot of the click that got its shooter into a car, and notes any other shot, so that a left click that
	 * fired is not also a punch and a trigger still held gets nobody into a car.
	 */
	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onWeaponShoot(WeaponShootEvent event) {
		if (!(event.getShooter() instanceof Player player)) return;

		UUID id = player.getUniqueId();
		if (carDamageState.isEntering(id)) {
			event.setCancelled(true);
			return;
		}
		// a swing that misses the car is still a click on it (CarDamageListener), a shot answers the click by itself
		if (event.getWeapon() instanceof MeleeWeapon) return;
		carDamageState.markFiring(id, System.currentTimeMillis());
		if (!carDamageState.markShot(id)) return;
		Bukkit.getScheduler().runTaskLater(carService.getPlugin(), () -> carDamageState.removeShot(id), 1L);
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onWeaponRaytraceImpact(WeaponRaytraceImpactEvent event) {
		Entity hit = event.getHitEntity();
		if (hit == null) return;

		applyShot(hit.getUniqueId(), event.getShooter(), event.getWeapon(), event.getDamage());
	}

	/**
	 * A bullet's damage to a car, by its cart's UUID: the entity hit above, or a model zone ({@code CarRayTargets}).
	 * Not a car, or the shooter's own ride: nothing.
	 *
	 * @since 0.24.0
	 */
	void applyShot(UUID entityUUID, @Nullable LivingEntity shooter, @Nullable Weapon weapon, double damage) {
		// a shot Bartizan gives no damage (a Dropoff past its base) deals nothing; a fraction still takes 1
		if (!(damage > 0)) return;

		VehicleSession session = carService.getVehicleRegistry().getByEntity(entityUUID);
		ParkedVehicle  parked  = carService.getParkedVehicle(entityUUID);
		if (session == null && parked == null) return;

		// Never damage the vehicle the shooter is currently riding — friendly fire on your own ride.
		Entity ride = shooter == null ? null : shooter.getVehicle();
		if (ride != null && entityUUID.equals(ride.getUniqueId())) {
			return;
		}

		int taken = Math.max(1, (int) Math.ceil(damage));

		// a melee swing is five rays, and each one that meets the car ends here
		if (shooter != null && weapon instanceof MeleeWeapon) {
			UUID id = shooter.getUniqueId();
			if (!carDamageState.markStruck(id, entityUUID)) return;
			Bukkit.getScheduler().runTaskLater(carService.getPlugin(),
			                                   () -> carDamageState.removeStruck(id, entityUUID), 1L);
			// a swing is a hit on the car like a punch, so another plugin may refuse it; a bullet publishes no event
			Entity car = (session != null ? session.getEntity() : parked.getEntity()).getBukkitEntity();
			if (CarDamageListener.fireCarDamage(car, shooter, taken)) return;
		}

		CarDamageMath.applyDamage(entityUUID, session, parked, taken, carService);
	}
}

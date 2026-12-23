package org.luckyraven.gangland.gadget.listener.car;

import com.cryptomorin.xseries.XAttribute;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.luckyraven.gangland.events.vehicle.CarDamageEvent;
import org.luckyraven.keystone.bean.autowire.AutowireTarget;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.access.CarAccessPolicy;
import org.luckyraven.gangland.gadget.car.message.CarMessageContract;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;

import java.util.UUID;

/**
 * Handles player-melee and environmental damage to car vehicles (active sessions and parked cars):
 *
 * <ul>
 *   <li>{@link VehicleDamageEvent} — player left-click. Bukkit fires this instead of
 *       {@code EntityDamageEvent} for vehicle entities. Uses melee weapon damage if held (via
 *       {@link CarMeleeWeaponLookup}, only when Bartizan is available); falls back to the raw punch value. Shift +
 *       left-click picks up a parked car. A left click on a click box over the car's drawn body arrives as an
 *       {@link EntityDamageByEntityEvent} on that box and takes the same path.</li>
 *   <li>{@link EntityDamageEvent} at {@code NORMAL} — explosions, fire, and other non-projectile
 *       sources. Projectile cause is skipped here to avoid double-counting with the raytracer hook.</li>
 * </ul>
 *
 * <p>The Bartizan-event-typed hooks (weapon explosion / raytracer impact damage) live in
 * {@link CarWeaponDamageListener} instead (WS7 G5, B6) — kept out of this always-loaded class so it carries zero
 * Bartizan symbols and {@code module.yml} can drop the hard {@code Plugins: [Bartizan]} dependency.
 */
@ListenerHandler
@RequiredArgsConstructor
@AutowireTarget({CarService.class, CarAccessPolicy.class, CarMessageContract.class, CarDamageState.class})
public class CarDamageListener implements Listener {

	private final CarService         carService;
	private final CarAccessPolicy    accessPolicy;
	private final CarMessageContract messages;
	private final CarDamageState     carDamageState;

	// ------------------------------------------------------------------
	// Right-click guard (prevents VehicleDamageEvent pickup false-positives)
	// ------------------------------------------------------------------

	/**
	 * Marks the player as having right-clicked a car entity this tick. Runs at {@code LOWEST} so it fires before any
	 * other listener (including {@code WeaponInteract}) can cancel the event. The flag is consumed by
	 * {@link #onVehicleDamage} to suppress a spurious pickup when Paper fires {@code VehicleDamageEvent} as a fallback
	 * after a cancelled right-click interact packet.
	 */
	@EventHandler(priority = EventPriority.LOWEST)
	public void onCarRightClick(PlayerInteractEntityEvent event) {
		if (event.getHand() != EquipmentSlot.HAND) return;
		if (carService.carOf(event.getRightClicked()) == null) return;
		UUID playerUUID = event.getPlayer().getUniqueId();
		carDamageState.markPendingRightClickInteract(playerUUID);
		// Clean up after 1 tick in case VehicleDamageEvent never fires for this interact
		Bukkit.getScheduler()
		      .runTaskLater(carService.getPlugin(), () -> carDamageState.removePendingRightClickInteract(playerUUID), 1L);
	}

	// ------------------------------------------------------------------
	// Player melee (left-click)
	// ------------------------------------------------------------------

	/**
	 * {@code EntityDamageEvent} does not fire when a player punches a Minecart; Bukkit fires {@code VehicleDamageEvent}
	 * instead, for every source. This handler applies melee weapon damage or vanilla punch damage, and any non-player
	 * damage as environmental damage. Shift + left-click while the car is parked picks it up.
	 */
	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onVehicleDamage(VehicleDamageEvent event) {
		if (!(event.getVehicle() instanceof Minecart)) return;

		UUID           entityUUID = event.getVehicle().getUniqueId();
		VehicleSession session    = carService.getVehicleRegistry().getByEntity(entityUUID);
		ParkedVehicle  parked     = carService.getParkedVehicle(entityUUID);
		if (session == null && parked == null) return;

		event.setCancelled(true);

		// T-KR3 (review M3): a thrown-grenade explosion damages a Minecart through VehicleDamageEvent (attacker =
		// the thrower), not EntityDamageEvent as onEntityDamage's own javadoc assumed — see
		// CarDamageState.recentWeaponExplosionDamage's javadoc for the full ordering. Without this check the
		// weapon-configured explosion damage applied by CarWeaponDamageListener.onWeaponEntityDamage was
		// immediately doubled here as an ordinary punch.
		if (carDamageState.consumeRecentWeaponExplosionDamage(entityUUID)) return;

		// A cart gets no EntityDamageEvent: every non-player source (console /damage, mobs, lava, a sourceless
		// explosion) arrives here. Left uncancelled, vanilla destroys the cart behind CarService and the parked
		// record brings the car back on the next start.
		if (!(event.getAttacker() instanceof Player player)) {
			int damage = Math.max(1, (int) Math.ceil(event.getDamage()));
			if (fireCarDamage(event.getVehicle(), null, damage)) return;
			CarDamageMath.applyDamage(entityUUID, session, parked, damage, carService);
			return;
		}

		leftClick(player, event.getVehicle(), session, parked, event.getDamage());
	}

	/** A player's left click on a car: on its cart, or on a click box over its body. */
	private void leftClick(Player player, Entity car, VehicleSession session, ParkedVehicle parked, double rawDamage) {
		UUID entityUUID = car.getUniqueId();

		// Shift + left-click on a parked car → pick it up.
		// Guard: if VehicleDamageEvent was caused by a right-click interact (Paper quirk where cancelling
		// PlayerInteractEntityEvent falls back to an attack packet), suppress the pickup entirely.
		boolean holdingWeapon = Settings.isBartizanAvailable() && CarMeleeWeaponLookup.isHoldingWeapon(player);
		if (parked != null && player.isSneaking() && !holdingWeapon) {
			if (carDamageState.consumePendingRightClickInteract(player.getUniqueId())) return;

			// GD-06: pickup returns the car item, so an ungated pickup was outright theft.
			if (!accessPolicy.canUse(player, parked.getPlacerUUID())) {
				player.sendMessage(messages.noPermission());
				return;
			}

			accessPolicy.revoke(entityUUID);
			carService.pickupCar(player, entityUUID);
			return;
		}

		// one click, one strike: the rays of its swing may have met the car already, or still will
		if (holdingWeapon) {
			UUID playerUUID = player.getUniqueId();
			if (!carDamageState.markStruck(playerUUID, entityUUID)) return;
			Bukkit.getScheduler()
			      .runTaskLater(carService.getPlugin(), () -> carDamageState.removeStruck(playerUUID, entityUUID), 1L);
		}

		int fallback = Math.max(1, (int) Math.ceil(rawDamage));
		int damage   = Settings.isBartizanAvailable() ? CarMeleeWeaponLookup.resolveMeleeDamage(player, fallback) :
				fallback;
		if (fireCarDamage(car, player, damage)) return;
		CarDamageMath.applyDamage(entityUUID, session, parked, damage, carService);
	}

	// ------------------------------------------------------------------
	// Explosions, fire, and other environmental sources
	// ------------------------------------------------------------------

	/**
	 * Handles explosions, fire, suffocation, and similar non-melee non-projectile damage. Projectile cause is
	 * deliberately skipped — weapon projectiles are handled in {@link #onProjectileHit} to guarantee the correct weapon
	 * damage value.
	 */
	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onEntityDamage(EntityDamageEvent event) {
		if (event.getCause() == EntityDamageEvent.DamageCause.PROJECTILE) return;

		Entity         entity     = event.getEntity();
		UUID           entityUUID = entity.getUniqueId();
		VehicleSession session    = carService.getVehicleRegistry().getByEntity(entityUUID);
		ParkedVehicle  parked     = carService.getParkedVehicle(entityUUID);
		if (session == null && parked == null) return;

		event.setCancelled(true);

		// A weapon-caused explosion already applied its configured damage via
		// CarWeaponDamageListener.onWeaponEntityDamage, fired before ThrowableAction's World#createExplosion
		// produces this vanilla event for the same vehicle — skip to avoid double damage. A plain (non-weapon)
		// explosion never populates the set, so it still falls through below.
		if (carDamageState.consumeRecentWeaponExplosionDamage(entityUUID)) return;

		int damage = Math.max(1, (int) Math.ceil(event.getDamage()));
		if (fireCarDamage(entity, null, damage)) return;
		CarDamageMath.applyDamage(entityUUID, session, parked, damage, carService);
	}

	/**
	 * A left click on a click box over a parked car's body is a left click on the car. The box itself never takes damage, and
	 * anything but a player's click on it is dropped: a blast reaches the car through its cart.
	 *
	 * <p>Not {@code ignoreCancelled}: with a weapon in hand Bartizan has already cancelled this event ({@code LOWEST}) and
	 * swung or fired. A shot that was fired is the click's damage, and so is a swing that struck the car; one that did not
	 * (the gun is empty or fires on the other button, the swing was too early or too short) counts as on the cart, unless he
	 * stands inside the body, where every click meets the box.
	 */
	@EventHandler(priority = EventPriority.NORMAL)
	public void onClickBoxDamage(EntityDamageEvent event) {
		Entity box = event.getEntity();
		Entity car = carService.carOf(box);
		if (car == null || car.getUniqueId().equals(box.getUniqueId())) return;

		boolean refused = event.isCancelled();
		event.setCancelled(true);
		if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK ||
		    !(event instanceof EntityDamageByEntityEvent hit) || !(hit.getDamager() instanceof Player player)) {
			return;
		}
		boolean armed = Settings.isBartizanAvailable() && CarMeleeWeaponLookup.isHoldingWeapon(player);
		if (armed ? carDamageState.hasShot(player.getUniqueId()) ||
		            CarEntityInteractListener.standsInBody(player, box, car) : refused) {
			return;
		}

		UUID           entityUUID = car.getUniqueId();
		VehicleSession session    = carService.getVehicleRegistry().getByEntity(entityUUID);
		ParkedVehicle  parked     = carService.getParkedVehicle(entityUUID);
		if (session == null && parked == null) return;

		leftClick(player, car, session, parked, attackDamage(player, event.getDamage()));
	}

	/**
	 * What this click would do to the cart. The server says 1 for every click on a box, whatever is in his hand, so the
	 * attack is worked out as vanilla does: the attack attribute, less for a hit before the hand is ready again.
	 */
	private static double attackDamage(Player player, double fallback) {
		AttributeInstance attack = player.getAttribute(XAttribute.ATTACK_DAMAGE.get());
		if (attack == null) return fallback;

		double ready = player.getAttackCooldown();
		return attack.getValue() * (0.2 + ready * ready * 0.8);
	}

	/**
	 * Publishes the cancellable {@link CarDamageEvent} for damage about to be applied to a car.
	 *
	 * @return {@code true} when a listener cancelled it, so the caller skips the damage
	 */
	private boolean fireCarDamage(Entity vehicle, Entity damager, int damage) {
		CarDamageEvent carDamage = new CarDamageEvent(vehicle, damager, damage);
		Bukkit.getPluginManager().callEvent(carDamage);
		return carDamage.isCancelled();
	}
}

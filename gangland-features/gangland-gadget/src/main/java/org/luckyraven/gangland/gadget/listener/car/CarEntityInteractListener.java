package org.luckyraven.gangland.gadget.listener.car;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.luckyraven.keystone.bean.autowire.AutowireTarget;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.util.ActionBarManager;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.access.CarAccessPolicy;
import org.luckyraven.gangland.gadget.car.message.CarMessageContract;
import org.luckyraven.gangland.gadget.car.theft.HotwireService;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.item.fuel.Fuel;
import org.luckyraven.gangland.item.fuel.FuelBar;

import java.util.UUID;

/**
 * Handles interaction with a placed (parked) car entity, by its cart or by a click box over its drawn body. It runs before
 * Bartizan (NORMAL), which would take the click for the weapon in hand. Plain right-click mounts the player. Shift + right-click is
 * intentionally ignored — pickup is handled by shift + left-click via {@link CarDamageListener}.
 */
@ListenerHandler
@AutowireTarget({CarService.class, CarMessageContract.class, CarAccessPolicy.class, HotwireService.class,
                 CarDamageState.class})
public class CarEntityInteractListener implements Listener {

	/** How long one click may still fire a weapon: a held button repeats every 4 ticks, and 2 more for a late packet. */
	private static final long ENTER_CLICK_TICKS = 6L;

	private final CarService         carService;
	private final CarMessageContract messages;
	private final CarAccessPolicy    accessPolicy;
	private final HotwireService     hotwire;
	private final CarDamageState     carDamageState;

	public CarEntityInteractListener(CarService carService, CarMessageContract messages,
	                                 CarAccessPolicy accessPolicy, HotwireService hotwire,
	                                 CarDamageState carDamageState) {
		this.hotwire        = hotwire;
		this.carService     = carService;
		this.messages       = messages;
		this.accessPolicy   = accessPolicy;
		this.carDamageState = carDamageState;
	}

	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onInteractEntity(PlayerInteractEntityEvent event) {
		if (event.getHand() != EquipmentSlot.HAND) return;

		Player player = event.getPlayer();
		Entity cart   = carService.carOf(event.getRightClicked());
		if (cart == null) return;

		UUID entityUUID = cart.getUniqueId();
		if (!carService.isParkedVehicle(entityUUID)) return;

		if (Settings.isBartizanAvailable() && CarMeleeWeaponLookup.isHoldingWeapon(player)) {
			enterArmed(event, player, cart);
			return;
		}

		event.setCancelled(true);

		// Shift + right-click is reserved for other actions (pickup = shift + left-click)
		if (player.isSneaking()) return;

		// GD-06: mounting and fuel-can refuelling never looked at who placed the car.
		ParkedVehicle target = carService.getParkedVehicle(entityUUID);
		if (target != null && !accessPolicy.canMount(player, target.getPlacerUUID(), entityUUID)) {
			ItemStack held = player.getInventory().getItemInMainHand();
			if (accessPolicy.canHotwire(player, target.getPlacerUUID()) && hotwire.isEnabled()
			    && hotwire.isLockpick(held)) {
				hotwire.start(player, cart, target.getPlacerUUID(), target.getCar().getCarId());
				return;
			}
			player.sendMessage(messages.noPermission());
			return;
		}

		// Fuel-can refueling: right-click the car while holding a matching fuel can
		ItemStack heldItem = player.getInventory().getItemInMainHand();
		if (Fuel.isFuelItem(heldItem)) {
			String        heldFuelKey = Fuel.getFuelKey(heldItem);
			ParkedVehicle parked      = carService.getParkedVehicle(entityUUID);

			// A granted thief may mount but never refuel: refuel keeps canUse
			if (target != null && !accessPolicy.canUse(player, target.getPlacerUUID())) {
				player.sendMessage(messages.noPermission());
				return;
			}

			if (parked != null) {
				Car car = parked.getCar();
				if (car.isFuelEnabled() && heldFuelKey != null && heldFuelKey.equals(car.getFuelKey())) {
					int canFuel = Fuel.getCurrentFuel(heldItem);
					if (canFuel <= 0) {
						ActionBarManager.send(player, messages.fuelCanEmpty());
						return;
					}

					int maxCarFuel     = parked.getMaxFuel();
					int currentCarFuel = parked.getFuel();
					int spaceInCar     = maxCarFuel - currentCarFuel;

					if (spaceInCar <= 0) {
						ActionBarManager.send(player, messages.fuelTankFull());
						return;
					}

					int toTransfer = Math.min(canFuel, spaceInCar);
					if (!carService.refuelParkedCar(entityUUID, toTransfer)) {
						ActionBarManager.send(player, messages.refuelFailed());
						return;
					}

					int newCarFuel  = parked.getFuel();
					int actualAdded = newCarFuel - currentCarFuel;
					player.getInventory().setItemInMainHand(Fuel.setCurrentFuel(heldItem, canFuel - actualAdded));

					player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.2f);
					ActionBarManager.send(player, FuelBar.render(newCarFuel, maxCarFuel));
					return;
				}
			}
		}

		if (carService.getVehicleRegistry().isPlayerDriving(player.getUniqueId())) {
			player.sendMessage(messages.alreadyDriving());
			return;
		}
		carService.mountCar(player, entityUUID);
	}

	/**
	 * A right click with a weapon in hand: he gets in when he may, else the click is left alone, without a word, and the gun
	 * fires. So is a click that does not mean the car: the repeat of a trigger he holds, or one from inside the body.
	 */
	private void enterArmed(PlayerInteractEntityEvent event, Player player, Entity cart) {
		UUID entityUUID = cart.getUniqueId();
		UUID playerUUID = player.getUniqueId();
		long now        = System.currentTimeMillis();
		if (carDamageState.isFiring(playerUUID, now)) {
			// a spray stops when its repeats go to the car, so they have to keep the mark themselves
			carDamageState.markFiring(playerUUID, now);
			return;
		}
		if (standsInBody(player, event.getRightClicked(), cart)) return;

		if (player.isSneaking() || carService.getVehicleRegistry().isPlayerDriving(playerUUID) ||
		    !accessPolicy.canMount(player, carService.getParkedVehicle(entityUUID).getPlacerUUID(), entityUUID)) {
			return;
		}

		carService.mountCar(player, entityUUID);
		// another listener may refuse the seat, and then the click stays his weapon's
		if (!cart.equals(player.getVehicle())) return;
		event.setCancelled(true);

		// Bartizan leaves a used click on a click box alone, but not one on the cart, and a button held a moment too long
		// is repeated as a click in the air
		carDamageState.markEntering(playerUUID);
		Bukkit.getScheduler()
		      .runTaskLater(carService.getPlugin(), () -> carDamageState.removeEntering(playerUUID), ENTER_CLICK_TICKS);
	}

	/**
	 * Whether the player's eyes are inside the click box he clicked, for example after he got out with no room at the doors.
	 * Every ray of his meets that box first, wherever he aims. Never true of the cart itself.
	 */
	static boolean standsInBody(Player player, Entity clicked, Entity cart) {
		if (clicked.getUniqueId().equals(cart.getUniqueId())) return false;

		BoundingBox box = clicked.getBoundingBox();
		return box != null && box.contains(player.getEyeLocation().toVector());
	}
}

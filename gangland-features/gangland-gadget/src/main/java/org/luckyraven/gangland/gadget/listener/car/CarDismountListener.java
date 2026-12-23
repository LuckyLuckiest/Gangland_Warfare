package org.luckyraven.gangland.gadget.listener.car;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.vehicle.VehicleExitEvent;
import lombok.CustomLog;
import org.luckyraven.gangland.events.vehicle.CarExitEvent;
import org.luckyraven.keystone.bean.autowire.AutowireTarget;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.gangland.core.downed.DownedPlayerRegistry;
import org.luckyraven.gangland.gadget.car.CarExitSpot;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;

/**
 * Handles the player exiting a car vehicle. Parks the vehicle in the world (keeps the entity alive) so the player can
 * later right-click to remount or shift+right-click to pick it up. Teleports the player to a safe exit position beside
 * the car: no block-clipping, and out of its click boxes, which would take every click he makes in there.
 *
 * <p>Listens to {@link VehicleExitEvent} rather than {@code EntityDismountEvent}: cars are minecarts, i.e.
 * {@code Vehicle}s, and the dismount event lives in {@code org.spigotmc} on the 1.16.5 compile floor but in
 * {@code org.bukkit} from 1.20.3 — no single class name compiles against the floor and loads on both.
 */
@CustomLog
@ListenerHandler
@AutowireTarget({CarService.class})
public class CarDismountListener implements Listener {

	private final CarService carService;

	public CarDismountListener(CarService carService) {
		this.carService = carService;
	}

	@EventHandler(priority = EventPriority.NORMAL)
	public void onDismount(VehicleExitEvent event) {
		if (!(event.getExited() instanceof Player player)) return;

		Entity vehicle = event.getVehicle();

		VehicleSession session = carService.getVehicleRegistry().getByEntity(vehicle.getUniqueId());
		if (session == null) return;
		// NPC drivers are never cancelled, parked or announced; checkGuards catches an unasked exit a tick later.
		if (session.isNpcDriven()) return;

		// Cancel dismounts that were not triggered by the player pressing shift (e.g. Minecraft
		// physics ejecting the player from a no-rail minecart). Death-caused dismounts are still
		// allowed through so the player can respawn normally.
		if (!player.isSneaking() && !player.isDead() && !DownedPlayerRegistry.isDowned(player.getUniqueId())) {
			event.setCancelled(true);
			return;
		}

		// Capture safe exit location before any entity manipulation
		Location at       = vehicle.getLocation();
		Location safeExit = CarExitSpot.beside(at, session.getTask() == null ? at.getYaw() : session.getTask().getCurrentYaw());

		String type = session.getCar().getCarId();
		carService.parkCar(vehicle.getUniqueId());
		Bukkit.getPluginManager().callEvent(new CarExitEvent(player, vehicle, true));
		log.debug("CAR_EVENT exit {} car={}", player.getName(), type);

		// Teleport one tick later so the dismount packet is fully processed first
		Bukkit.getScheduler().runTaskLater(carService.getPlugin(), () -> {
			if (player.isOnline()) {
				safeExit.setYaw(player.getLocation().getYaw());
				safeExit.setPitch(player.getLocation().getPitch());
				player.teleport(safeExit);
			}
		}, 1L);
	}
}

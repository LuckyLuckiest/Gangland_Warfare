package org.luckyraven.gangland.gadget.listener.car;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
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
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;

/**
 * Handles the player exiting a car vehicle. Parks the vehicle in the world (keeps the entity alive) so the player can
 * later right-click to remount or shift+right-click to pick it up. Teleports the player to a safe exit position to
 * prevent block-clipping on dismount.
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
		Location safeExit = findSafeExitLocation(vehicle.getLocation());

		String type = session.getCar().getCarId();
		carService.parkCar(vehicle.getUniqueId());
		Bukkit.getPluginManager().callEvent(new CarExitEvent(player, vehicle, true));
		log.debug("CAR_EVENT exit {} car={}", player.getName(), type);

		// Teleport one tick later so the dismount packet is fully processed first
		Bukkit.getScheduler().runTaskLater(carService.getPlugin(), () -> {
			if (player.isOnline()) {
				player.teleport(safeExit);
			}
		}, 1L);
	}

	/**
	 * Scans upward from the minecart position until a 2-block-tall gap is found. Falls back to 1 block above base if
	 * nothing clear is found within 5 blocks.
	 */
	private Location findSafeExitLocation(Location base) {
		World world = base.getWorld();
		if (world == null) {
			return base.clone().add(0, 1, 0);
		}

		for (int dy = 0; dy <= 5; dy++) {
			Location candidate = base.clone().add(0, dy, 0);
			Block    feet      = world.getBlockAt(candidate);
			Block    head      = world.getBlockAt(candidate.clone().add(0, 1, 0));
			if (feet.isPassable() && head.isPassable()) {
				return candidate;
			}
		}

		return base.clone().add(0, 1, 0);
	}
}

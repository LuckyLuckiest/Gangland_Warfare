package org.luckyraven.gangland.gadget.car.npc;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.luckyraven.gangland.events.vehicle.CarExitEvent;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarExitSpot;
import org.luckyraven.gangland.gadget.car.CarPaint;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;
import org.luckyraven.gangland.vehicle.CarFacts;
import org.luckyraven.gangland.vehicle.NpcCars;
import org.luckyraven.keystone.util.ChatUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The gadget module's {@link NpcCars}: a thin adapter over {@link CarService}.
 */
@CustomLog
public class GadgetNpcCars implements NpcCars {

	private final CarService carService;

	public GadgetNpcCars(CarService carService) {
		this.carService = carService;
	}

	@Override
	public Optional<Entity> spawn(String carId, Location at, UUID owner) {
		UUID id = carService.placeTransient(carId, at, owner);
		if (id == null) {
			return Optional.empty();
		}

		ParkedVehicle parked = carService.getParkedVehicle(id);
		if (parked == null) {
			return Optional.empty();
		}
		return Optional.ofNullable(parked.getEntity().getBukkitEntity());
	}

	@Override
	public boolean seat(Entity car, LivingEntity driver) {
		if (!carService.isTransient(car.getUniqueId())) {
			return false;
		}
		return carService.mountNpc(driver, car.getUniqueId());
	}

	@Override
	public void steer(Entity car, boolean forward, List<Location> path) {
		Objects.requireNonNull(path, "path");

		VehicleSession session = carService.sessionOf(car.getUniqueId());
		if (session == null || !session.isNpcDriven()) {
			return;
		}
		session.setInput(forward, false, false, false);
		session.setSteerPath(new ArrayList<>(path));
	}

	@Override
	public void park(Entity car) {
		VehicleSession session = carService.sessionOf(car.getUniqueId());
		if (session != null && session.isNpcDriven()) {
			carService.parkCar(car.getUniqueId());
		}
	}

	@Override
	public void remove(Entity car) {
		UUID id = car.getUniqueId();
		if (!carService.isTransient(id)) {
			return;
		}
		for (Entity passenger : car.getPassengers()) {
			if (passenger instanceof Player player && player.isValid() && !player.isDead() && !player.hasMetadata("NPC")) {
				return;
			}
		}
		carService.destroyCar(id, false);
	}

	@Override
	public Optional<CarFacts> factsOf(Entity entity) {
		// a click box over the body stands for the car, as it does for the gadget module's own listeners
		Entity cart = carService.carOf(entity);
		if (cart == null) {
			return Optional.empty();
		}

		UUID           id      = cart.getUniqueId();
		VehicleSession session = carService.sessionOf(id);
		ParkedVehicle  parked  = session == null ? carService.getParkedVehicle(id) : null;
		if (session == null && parked == null) {
			return Optional.empty();
		}

		Car      car = session != null ? session.getCar() : parked.getCar();
		CarPaint own = session != null ? session.getPaint() : parked.getPaint();
		return Optional.of(new CarFacts(car.getCarId(), ChatColor.stripColor(ChatUtil.color(car.getDisplayName())),
		                                car.colorNameOf(own)));
	}

	@Override
	public boolean putOut(Player driver) {
		VehicleSession session = carService.getSession(driver);
		Entity         car     = session == null ? null : session.getEntity().getBukkitEntity();
		if (car == null) {
			return false;
		}

		Location at   = car.getLocation();
		Location exit = CarExitSpot.beside(at, session.getTask() == null ? at.getYaw() : session.getTask().getCurrentYaw());

		// parkCar ends the session before it ejects him, so CarDismountListener does not hold him in
		carService.parkCar(car.getUniqueId());
		if (car.equals(driver.getVehicle())) {
			return false;
		}

		Bukkit.getPluginManager().callEvent(new CarExitEvent(driver, car, true));
		log.debug("CAR_EVENT exit {} car={}", driver.getName(), session.getCar().getCarId());

		// At once, unlike his own exit: he has left the car already, and the caller may move him on right after (jail)
		exit.setYaw(driver.getLocation().getYaw());
		exit.setPitch(driver.getLocation().getPitch());
		driver.teleport(exit);
		return true;
	}
}

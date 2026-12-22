package org.luckyraven.gangland.gadget.listener.car;

import lombok.CustomLog;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.luckyraven.gangland.events.vehicle.CarSpikedEvent;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.ParkedCar;
import org.luckyraven.gangland.gadget.car.message.TyreMessages;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;
import org.luckyraven.keystone.bean.autowire.AutowireTarget;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.util.ActionBarManager;

import java.util.List;
import java.util.UUID;

/**
 * Makes a car limp when it crosses a spike strip ({@link CarSpikedEvent}). A driven car gets the absolute multiplier,
 * the durability cost and the flat flag, and is destroyed at zero durability through {@link CarDamageMath}. A parked
 * car is only flagged and damaged. Either one loses its list of shot tyres: flat with none listed = every tyre is gone.
 */
@CustomLog
@ListenerHandler
@AutowireTarget({CarService.class, TyreMessages.class})
public class CarSpikeListener implements Listener {

	private final CarService    carService;
	private final TyreMessages messages;

	public CarSpikeListener(CarService carService, TyreMessages messages) {
		this.carService = carService;
		this.messages   = messages;
	}

	@EventHandler
	public void onCarSpiked(CarSpikedEvent event) {
		Entity vehicle     = event.getVehicle();
		UUID   vehicleUUID = vehicle == null ? null : vehicle.getUniqueId();
		log.info("SPIKE hit {} car={} mult={} dmg={}", event.getDriver(), vehicleUUID, event.getSpeedMultiplier(),
		         event.getDurabilityCost());

		VehicleSession session = findSession(vehicleUUID, event.getDriver());
		if (session != null) {
			session.setSpeedMultiplier(event.getSpeedMultiplier());
			session.setFlat(true);
			session.setHiddenParts(List.of());
			CarDamageMath.applyDamage(session.getEntity().getEntityUUID(), session, null, event.getDurabilityCost(),
			                          carService);
			if (session.getDriver() != null) {
				ActionBarManager.send(session.getDriver(), messages.tyresShredded());
			}
			return;
		}

		if (vehicleUUID == null) {
			return;
		}
		ParkedVehicle parked = carService.getParkedVehicle(vehicleUUID);
		if (parked == null) {
			return;
		}
		parked.setHiddenParts(List.of());
		ParkedCar record = carService.getParkedCarRecords().get(vehicleUUID);
		if (record != null) record.setHiddenParts(List.of());
		// saves the record
		carService.markFlat(vehicle, event.getSpeedMultiplier());
		carService.damageParkedCar(vehicleUUID, event.getDurabilityCost());
	}

	private VehicleSession findSession(UUID vehicleUUID, Player driver) {
		VehicleSession session = vehicleUUID == null ? null : carService.getVehicleRegistry().getByEntity(vehicleUUID);
		if (session == null && driver != null) {
			session = carService.getVehicleRegistry().getByPlayer(driver.getUniqueId());
		}
		return session;
	}

}

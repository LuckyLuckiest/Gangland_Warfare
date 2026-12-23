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
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.keystone.bean.autowire.AutowireTarget;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.sound.SoundEffect;
import org.luckyraven.keystone.util.ActionBarManager;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Makes a car limp when it crosses a spike strip ({@link CarSpikedEvent}). A driven car gets the absolute multiplier,
 * the durability cost and the flat flag, and is destroyed at zero durability through {@link CarDamageMath}. A parked
 * car is only flagged and damaged. Either one loses its list of shot and damaged tyres: flat with none listed = every
 * tyre is gone. That is one sound for the whole car, and none for a car that had no tyre left.
 */
@CustomLog
@ListenerHandler
@AutowireTarget({CarService.class, TyreMessages.class, GadgetPhysicsConfig.class})
public class CarSpikeListener implements Listener {

	private final CarService          carService;
	private final TyreMessages        messages;
	private final GadgetPhysicsConfig settings;

	public CarSpikeListener(CarService carService, TyreMessages messages, GadgetPhysicsConfig settings) {
		this.carService = carService;
		this.messages   = messages;
		this.settings   = settings;
	}

	@EventHandler
	public void onCarSpiked(CarSpikedEvent event) {
		Entity vehicle     = event.getVehicle();
		UUID   vehicleUUID = vehicle == null ? null : vehicle.getUniqueId();
		log.info("SPIKE hit {} car={} mult={} dmg={}", event.getDriver(), vehicleUUID, event.getSpeedMultiplier(),
		         event.getDurabilityCost());

		VehicleSession session = findSession(vehicleUUID, event.getDriver());
		if (session != null) {
			if (hasTyre(session.getEntity().getEntityUUID(), session.isFlat(), session.getHiddenParts())) playBurst(event);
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
		ParkedCar   record     = carService.getParkedCarRecords().get(vehicleUUID);
		double      multiplier = record != null ? record.getTyreMultiplier() : parked.getTyreMultiplier();
		Set<String> listed     = record != null ? record.getHiddenParts() : parked.getHiddenParts();
		if (hasTyre(vehicleUUID, multiplier < 1, listed)) playBurst(event);
		parked.setHiddenParts(List.of());
		if (record != null) record.setHiddenParts(List.of());
		// saves the record
		carService.markFlat(vehicle, event.getSpeedMultiplier());
		carService.damageParkedCar(vehicleUUID, event.getDurabilityCost());
	}

	/**
	 * A flat car with none listed lost every tyre to a strip. Listed ones may also cover the whole drawn model, shot off
	 * one by one; a damaged tyre's entry is not its name, so it still counts as a tyre.
	 */
	private boolean hasTyre(UUID cart, boolean flat, Collection<String> listed) {
		if (!flat) return true;
		if (listed.isEmpty()) return false;

		Set<String> drawn = carService.drawnTyres(cart);
		return drawn.isEmpty() || !listed.containsAll(drawn);
	}

	private void playBurst(CarSpikedEvent event) {
		SoundEffect sound = settings.getCarTyreBurstSound();
		if (sound != null) sound.playAtLocation(event.getAt());
	}

	private VehicleSession findSession(UUID vehicleUUID, Player driver) {
		VehicleSession session = vehicleUUID == null ? null : carService.getVehicleRegistry().getByEntity(vehicleUUID);
		if (session == null && driver != null) {
			session = carService.getVehicleRegistry().getByPlayer(driver.getUniqueId());
		}
		return session;
	}

}

package org.luckyraven.gangland.gadget.car.npc;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.vehicle.NpcCars;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The gadget module's {@link NpcCars}: a thin adapter over {@link CarService}. TDD stub (lane npc-cars-seam).
 */
public class GadgetNpcCars implements NpcCars {

	private final CarService carService;

	public GadgetNpcCars(CarService carService) {
		this.carService = carService;
	}

	@Override
	public Optional<Entity> spawn(String carId, Location at, UUID owner) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public boolean seat(Entity car, LivingEntity driver) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void steer(Entity car, boolean forward, List<Location> path) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void park(Entity car) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void remove(Entity car) {
		throw new UnsupportedOperationException("TDD stub");
	}
}

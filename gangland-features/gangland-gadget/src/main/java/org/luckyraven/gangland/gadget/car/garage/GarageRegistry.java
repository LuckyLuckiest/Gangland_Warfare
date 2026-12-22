package org.luckyraven.gangland.gadget.car.garage;

import lombok.CustomLog;
import org.bukkit.Location;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.data.region.RegionShape;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.persistence.repository.IRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * The garages, in memory and in the {@code garage} table. Every change is saved at once.
 *
 * @since 0.24.0
 */
@CustomLog
public final class GarageRegistry implements BeanLifecycle {

	/** Blocks the box reaches below the lower and above the higher corner, so two corners on a floor hold a car. */
	static final int BELOW = 1;
	static final int ABOVE = 4;

	private final IRepository<Garage>      repository;
	private final TreeMap<Integer, Garage> garages = new TreeMap<>();

	public GarageRegistry(IRepository<Garage> repository) {
		this.repository = repository;

		repository.setDataSupplier(garages::values);
	}

	/** Adds the box between two corners of one world; the caller has checked the worlds and the name. */
	public Garage create(String name, Location corner1, Location corner2) {
		RegionShape.Cuboid box = RegionShape.Cuboid.of(
				corner1.getBlockX(), Math.min(corner1.getBlockY(), corner2.getBlockY()) - BELOW, corner1.getBlockZ(),
				corner2.getBlockX(), Math.max(corner1.getBlockY(), corner2.getBlockY()) + ABOVE, corner2.getBlockZ());
		int id = garages.isEmpty() ? 1 : garages.lastKey() + 1;
		return store(new Garage(id, name, corner1.getWorld().getName(), box, null));
	}

	/** Puts or moves the mechanic's spot; returns the garage as it is now. */
	public Garage placeMechanic(Garage garage, Location at) {
		return store(new Garage(garage.id(), garage.name(), garage.world(), garage.box(),
		                        new Garage.Spot(at.getX(), at.getY(), at.getZ(), at.getYaw())));
	}

	public void remove(Garage garage) {
		garages.remove(garage.id());
		repository.delete(garage);
	}

	public @Nullable Garage get(int id) {
		return garages.get(id);
	}

	/** The garage of that name, ignoring case. */
	public @Nullable Garage get(String name) {
		for (Garage garage : garages.values()) if (garage.name().equalsIgnoreCase(name)) return garage;
		return null;
	}

	/** The garage a car or a player at {@code at} is in; the oldest one where two overlap. */
	public @Nullable Garage at(Location at) {
		for (Garage garage : garages.values()) if (garage.contains(at)) return garage;
		return null;
	}

	/** Every garage, by id. */
	public List<Garage> all() {
		return new ArrayList<>(garages.values());
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		garages.clear();
		for (Garage garage : repository.loadAll()) garages.put(garage.id(), garage);
		log.debug("CAR_EVENT garages loaded={}", garages.size());
	}

	private Garage store(Garage garage) {
		garages.put(garage.id(), garage);
		repository.save(garage);
		return garage;
	}

}

package org.luckyraven.gangland.gadget.car.vehicle;

import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarPaint;
import org.luckyraven.gangland.gadget.car.ExhaustSide;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Represents a car that has been placed in the world but is not currently being driven. Data is preserved through
 * server reloads via {@link org.bukkit.persistence.PersistentDataContainer} stored on the underlying entity.
 */
@Getter
public class ParkedVehicle {

	private final VehicleEntity entity;
	private final Car           car;
	private final UUID          placerUUID;
	@Nullable
	private final ExhaustSide   exhaustSide;
	private final int           maxFuel;
	private       int           fuel;
	@Setter
	private       int           durability;
	/**
	 * The flat-tyre multiplier (1.0 = fresh tyres), the hidden model groups and the heading of a car with no
	 * {@code ParkedCar} record (a transient car): in memory only, read when there is no record. With a record that one is
	 * right, this one may be older. A NaN yaw = unknown.
	 *
	 * @since 0.24.0
	 */
	@Setter
	private       double        tyreMultiplier = 1.0;
	private final Set<String>   hiddenParts    = new LinkedHashSet<>();
	@Setter
	private       float         yaw            = Float.NaN;
	/**
	 * The car's own paint over its type's; the same value as on its {@code ParkedCar} record, when it has one.
	 *
	 * @since 0.24.0
	 */
	@Setter
	private       CarPaint      paint          = CarPaint.NONE;

	public ParkedVehicle(VehicleEntity entity, Car car, UUID placerUUID, int fuel, int maxFuel, int durability,
	                     @Nullable ExhaustSide exhaustSide) {
		this.entity      = entity;
		this.car         = car;
		this.placerUUID  = placerUUID;
		this.fuel        = fuel;
		this.maxFuel     = maxFuel;
		this.durability  = durability;
		this.exhaustSide = exhaustSide;
	}

	public void damage(int amount) {
		durability = Math.max(0, durability - amount);
	}

	public void addFuel(int amount) {
		fuel = Math.max(0, fuel + amount);
	}

	public boolean isDestroyed() {
		return durability <= 0;
	}

	/** Replaces the hidden parts with a copy of {@code parts}. */
	public void setHiddenParts(Collection<String> parts) {
		hiddenParts.clear();
		hiddenParts.addAll(parts);
	}

	/** Copies the in-memory tyre state, heading and paint of {@code from}, for a rebuilt entry of the same car. */
	public void keepStateOf(ParkedVehicle from) {
		tyreMultiplier = from.tyreMultiplier;
		yaw            = from.yaw;
		paint          = from.paint;
		setHiddenParts(from.hiddenParts);
	}
}

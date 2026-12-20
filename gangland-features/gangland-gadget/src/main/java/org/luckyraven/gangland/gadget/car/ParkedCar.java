package org.luckyraven.gangland.gadget.car;

import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Persistent data record for a parked car stored in the database. Contains only serialisable fields — no live entity
 * references. The {@code dbId} is a stable UUID string assigned once at placement time and used as the database primary
 * key across server restarts.
 */
@Getter
public class ParkedCar {

	private final String      dbId;
	private final String      carId;
	private final String      world;
	private final double      x;
	private final double      y;
	private final double      z;
	private final float       yaw;
	@Nullable
	private final UUID        placerUUID;
	@Nullable
	private final ExhaustSide exhaustSide;
	private final int         maxFuel;
	@Setter
	private       int         fuel;
	@Setter
	private       int         durability;
	/**
	 * Flat-tyre speed multiplier persisted with the record (1.0 = fresh tyres).
	 */
	@Setter
	private       double      tyreMultiplier = 1.0;
	/**
	 * The names of the model groups hidden on this car (a shot tyre), in insertion order; the live set.
	 *
	 * @since 0.25.0
	 */
	private final Set<String> hiddenParts    = new LinkedHashSet<>();

	public ParkedCar(String dbId, String carId, String world, double x, double y, double z, float yaw, int fuel,
	                 int maxFuel, int durability, @Nullable UUID placerUUID, @Nullable ExhaustSide exhaustSide) {
		this.dbId        = dbId;
		this.carId       = carId;
		this.world       = world;
		this.x           = x;
		this.y           = y;
		this.z           = z;
		this.yaw         = yaw;
		this.fuel        = fuel;
		this.maxFuel     = maxFuel;
		this.durability  = durability;
		this.placerUUID  = placerUUID;
		this.exhaustSide = exhaustSide;
	}

	/** Replaces the hidden parts with a copy of {@code parts}. */
	public void setHiddenParts(Collection<String> parts) {
		hiddenParts.clear();
		hiddenParts.addAll(parts);
	}
}

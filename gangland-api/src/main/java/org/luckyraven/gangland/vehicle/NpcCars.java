package org.luckyraven.gangland.vehicle;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Cars a non-player can drive. cops-n-crooks pulls the implementation per call from the container (never cached);
 * gadget's {@code GadgetNpcCars} bean implements it. Bukkit and JDK types only, so no gadget or Keystone type reaches
 * gangland-api.
 *
 * @since 3.1
 */
public interface NpcCars {

	/**
	 * Spawns a non-player car of {@code carType} at {@code at} for the given owner.
	 *
	 * @param carType the configured car type
	 * @param at      where the car is spawned
	 * @param owner   the id the car is spawned for (the cop it belongs to)
	 * @return the spawned car, or empty when the spawn failed
	 */
	Optional<Entity> spawn(String carType, Location at, UUID owner);

	/**
	 * Seats {@code body} in {@code car}.
	 *
	 * @param car  the car to board
	 * @param body the living entity that should sit in the car
	 * @return {@code true} when the body is seated; {@code false} when it is not, and the car is left parked
	 */
	boolean seat(Entity car, LivingEntity body);

	/**
	 * Drives {@code car} along {@code path}, or brakes when {@code driving} is {@code false}. A no-op on a
	 * player-driven or non-transient car.
	 *
	 * @param car     the car to steer
	 * @param driving {@code true} to drive along the path, {@code false} to brake
	 * @param path    the points to drive through, in order
	 * @throws NullPointerException when {@code path} is {@code null}
	 */
	void steer(Entity car, boolean driving, List<Location> path);

	/**
	 * Stops {@code car} and leaves it parked. A no-op on a player-driven or non-transient car.
	 *
	 * @param car the car to park
	 */
	void park(Entity car);

	/**
	 * Despawns {@code car} (ejects its passengers and removes it). Refuses a car with a player passenger, and is a
	 * no-op on a player-driven or non-transient car.
	 *
	 * @param car the car to remove
	 */
	void remove(Entity car);
}
